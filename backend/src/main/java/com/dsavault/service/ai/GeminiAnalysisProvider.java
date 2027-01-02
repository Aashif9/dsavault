package com.dsavault.service.ai;

import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import com.dsavault.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class GeminiAnalysisProvider implements AiAnalysisProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiAnalysisProvider.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String baseUrl;
    private final String defaultModel;
    private final int maxRetries;
    private final long minIntervalMs;
    private long lastRequestEpochMs = 0L;

    @Autowired
    public GeminiAnalysisProvider(
            ObjectMapper objectMapper,
            @Value("${app.gemini.api-key:}") String apiKey,
            @Value("${app.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${app.gemini.default-model:gemini-3.8-flash}") String defaultModel,
            @Value("${app.gemini.requests-per-minute:15}") int rpm,
            @Value("${app.gemini.max-retries:3}") int maxRetries) {
        this(objectMapper, defaultRestClientBuilder(), apiKey, baseUrl, defaultModel, rpm, maxRetries);
    }

    GeminiAnalysisProvider(
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder,
            String apiKey,
            String baseUrl,
            String defaultModel,
            int rpm,
            int maxRetries) {
        this.objectMapper = objectMapper;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
        this.maxRetries = Math.max(1, maxRetries);
        this.minIntervalMs = rpm > 0 ? Math.max(200L, 60_000L / rpm) : 1000L;
        this.restClient = restClientBuilder
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    private static RestClient.Builder defaultRestClientBuilder() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(10_000);
        requestFactory.setReadTimeout(60_000);
        return RestClient.builder().requestFactory(requestFactory);
    }

    @Override
    public StructuredAnalysisResult analyze(Problem problem, Submission submission, String model) {
        String effectiveKey = (submission.getUser() != null && submission.getUser().getGeminiApiKey() != null && !submission.getUser().getGeminiApiKey().isBlank())
                ? submission.getUser().getGeminiApiKey().trim()
                : apiKey;
        if (effectiveKey.isEmpty()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "GEMINI_API_KEY is not configured. Add your Gemini API key in Settings or set GEMINI_API_KEY.");
        }
        if (submission.getSourceCode() == null || submission.getSourceCode().isBlank()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Submission has no source code to analyze.");
        }

        String chosenModel = (model != null && !model.isBlank()) ? model : defaultModel;
        String prompt = buildPrompt(problem, submission);

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of(
                        "parts", List.of(Map.of("text", prompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "responseMimeType", "application/json"
                )
        );

        String url = String.format("%s/models/%s:generateContent?key=%s", baseUrl, chosenModel, effectiveKey);

        Exception lastError = null;
        for (int attempt = 1; attempt <= maxRetries; attempt++) {
            throttle();
            try {
                JsonNode response = restClient.post()
                        .uri(url)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);

                String rawJson = extractCandidateText(response);
                UsageMetadata usage = extractUsageMetadata(response);
                return parseStructuredResult(rawJson, usage);
            } catch (ApiException e) {
                if (e.getStatus() == HttpStatus.SERVICE_UNAVAILABLE || e.getStatus() == HttpStatus.UNPROCESSABLE_ENTITY) {
                    throw e;
                }
                lastError = e;
                log.warn("Gemini attempt {}/{} failed for {}: {}", attempt, maxRetries, problem.getTitleSlug(), sanitizeError(e.getMessage(), effectiveKey));
            } catch (HttpClientErrorException e) {
                String sanitized = sanitizeError(e.getMessage(), effectiveKey);
                if (e.getStatusCode().value() != 429) {
                    log.warn("Gemini non-retryable HTTP {} for {}: {}", e.getStatusCode().value(), problem.getTitleSlug(), sanitized);
                    throw new ApiException(HttpStatus.BAD_GATEWAY, "Gemini API error (" + e.getStatusCode().value() + "): " + sanitized);
                }
                lastError = e;
                log.warn("Gemini rate limited (429) on attempt {}/{} for {}: {}", attempt, maxRetries, problem.getTitleSlug(), sanitized);
                if (sanitized.contains("limit: 0")) {
                    throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                            "Gemini quota limit is 0 for model " + chosenModel + ": " + sanitized);
                }
                sleepBeforeRetry(attempt, e.getResponseHeaders());
            } catch (Exception e) {
                lastError = e;
                String sanitized = sanitizeError(e.getMessage(), effectiveKey);
                log.warn("Gemini API attempt {}/{} failed for {}: {}", attempt, maxRetries, problem.getTitleSlug(), sanitized);
                sleepBeforeRetry(attempt, null);
            }
        }
        String finalMessage = lastError != null ? sanitizeError(lastError.getMessage(), effectiveKey) : "unknown";
        throw new ApiException(HttpStatus.BAD_GATEWAY,
                "Gemini API failed after " + maxRetries + " attempts: " + finalMessage);
    }

    private void sleepBeforeRetry(int attempt, HttpHeaders headers) {
        if (attempt >= maxRetries) {
            return;
        }
        long delayMs = 2000L * (1L << Math.min(attempt - 1, 4)) + ThreadLocalRandom.current().nextLong(250, 750);
        if (headers != null) {
            String retryAfter = headers.getFirst(HttpHeaders.RETRY_AFTER);
            if (retryAfter != null && !retryAfter.isBlank()) {
                try {
                    long seconds = Long.parseLong(retryAfter.trim());
                    if (seconds > 0) {
                        delayMs = Math.min(seconds * 1000L, 60_000L);
                    }
                } catch (NumberFormatException ignored) {
                    // Fallback to exponential backoff if Retry-After is an HTTP date
                }
            }
        }
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Analysis interrupted");
        }
    }

    private String sanitizeError(String message, String key) {
        if (message == null) return "unknown";
        if (key == null || key.isBlank()) return message;
        return message.replace(key, "***");
    }

    private record UsageMetadata(Integer inputTokens, Integer outputTokens, Integer totalTokens) {}

    private UsageMetadata extractUsageMetadata(JsonNode response) {
        if (response == null) return new UsageMetadata(null, null, null);
        JsonNode usage = response.path("usageMetadata");
        if (usage.isMissingNode() || usage.isNull()) {
            return new UsageMetadata(null, null, null);
        }
        Integer inputTokens = usage.hasNonNull("promptTokenCount") ? usage.get("promptTokenCount").asInt() : null;
        Integer outputTokens = usage.hasNonNull("candidatesTokenCount") ? usage.get("candidatesTokenCount").asInt() : null;
        Integer totalTokens = usage.hasNonNull("totalTokenCount") ? usage.get("totalTokenCount").asInt() : null;
        return new UsageMetadata(inputTokens, outputTokens, totalTokens);
    }

    private synchronized void throttle() {
        long now = System.currentTimeMillis();
        long wait = (lastRequestEpochMs + minIntervalMs) - now;
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        lastRequestEpochMs = System.currentTimeMillis();
    }

    private String extractCandidateText(JsonNode response) {
        if (response == null) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Empty response from Gemini API");
        }
        JsonNode candidates = response.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "No candidates returned by Gemini API");
        }
        String text = candidates.get(0).path("content").path("parts").get(0).path("text").asText("");
        if (text.isBlank()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Empty candidate text from Gemini API");
        }
        // Strip markdown fences if any
        text = text.trim();
        if (text.startsWith("```")) {
            text = text.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        return text;
    }

    private StructuredAnalysisResult parseStructuredResult(String rawJson, UsageMetadata usage) {
        try {
            String cleaned = rawJson.trim();
            int firstBrace = cleaned.indexOf('{');
            int lastBrace = cleaned.lastIndexOf('}');
            if (firstBrace >= 0 && lastBrace > firstBrace) {
                cleaned = cleaned.substring(firstBrace, lastBrace + 1);
            }
            // Escape stray backslashes (e.g. \c, \d, \s) that are not valid JSON escape sequences
            cleaned = cleaned.replaceAll("\\\\(?![\"\\\\/bfnrtu])", "\\\\\\\\");
            JsonNode node = objectMapper.readTree(cleaned);
            List<String> topics = new ArrayList<>();
            JsonNode topicsNode = node.path("suggestedTopics");
            if (topicsNode.isArray()) {
                for (JsonNode t : topicsNode) {
                    if (t.isTextual() && !t.asText().isBlank()) {
                        topics.add(t.asText().trim());
                    }
                }
            }
            return new StructuredAnalysisResult(
                    node.path("incompleteOrAmbiguous").asBoolean(false),
                    node.path("problemUnderstanding").asText(""),
                    node.path("detectedApproach").asText("Unknown"),
                    node.path("secondaryTechnique").asText(""),
                    node.path("dataStructuresUsed").asText(""),
                    node.path("dsaPattern").asText("General"),
                    node.path("intuition").asText(""),
                    node.path("stepByStep").asText(""),
                    node.path("whyItWorks").asText(""),
                    node.path("bruteForce").asText(""),
                    node.path("optimizedApproach").asText(""),
                    node.path("timeComplexity").asText("Unknown"),
                    node.path("timeComplexityExplanation").asText(""),
                    node.path("spaceComplexity").asText("Unknown"),
                    node.path("spaceComplexityExplanation").asText(""),
                    node.path("edgeCases").asText(""),
                    node.path("codeWalkthrough").asText(""),
                    node.path("commonMistakes").asText(""),
                    node.path("revisionSummary").asText(""),
                    node.path("relatedPatterns").asText(""),
                    topics,
                    usage.inputTokens(),
                    usage.outputTokens(),
                    usage.totalTokens()
            );
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Failed to parse Gemini JSON response: " + e.getMessage());
        }
    }

    private String buildPrompt(Problem problem, Submission submission) {
        return """
                You are a senior algorithms engineer analyzing a developer's ACTUAL LeetCode submission for personal interview revision.
                RULES:
                1. Analyze ONLY the actual submitted code below — do NOT invent an algorithm that is not in the code.
                2. Clearly distinguish between what the user's code implements vs. any suggested optimal improvement.
                3. Validate time and space complexity against the actual loops, recursion depth, and data structures in the code.
                4. If the code is incomplete, truncated, or ambiguous, set "incompleteOrAmbiguous": true.
                5. Keep explanations concise, technical, and interview-ready.

                Problem: %s (Slug: %s, Difficulty: %s)
                Language: %s

                Submitted Source Code:
                ```%s
                %s
                ```

                Return a single JSON object with these exact keys:
                {
                  "incompleteOrAmbiguous": false,
                  "problemUnderstanding": "What the problem asks and its core challenge",
                  "detectedApproach": "Concise name of primary algorithm implemented",
                  "secondaryTechnique": "Secondary technique if any, else empty string",
                  "dataStructuresUsed": "Comma-separated data structures actually used in code",
                  "dsaPattern": "Canonical DSA pattern (e.g., Sliding Window, Prefix Sum, Two Pointers, Binary Search, Monotonic Stack, DFS, BFS, Dynamic Programming, Backtracking, Union Find, Topological Sorting, Heaps, Hashing, Greedy, Tries, Intervals, Matrix, Bit Manipulation)",
                  "intuition": "Clear explanation of how the implemented approach works",
                  "stepByStep": "Numbered step-by-step execution stages of this code",
                  "whyItWorks": "Reasoning/invariant behind why this algorithm is correct",
                  "bruteForce": "Straightforward brute force alternative and its complexity",
                  "optimizedApproach": "Whether this code is already optimal or how it can be improved",
                  "timeComplexity": "Big-O time complexity e.g. O(N log N)",
                  "timeComplexityExplanation": "Justification based on actual loops/recursion",
                  "spaceComplexity": "Big-O auxiliary space complexity e.g. O(N)",
                  "spaceComplexityExplanation": "Justification based on allocated structures and call stack",
                  "edgeCases": "Key edge cases and boundary conditions",
                  "codeWalkthrough": "Walkthrough of key loops, conditions, and state updates",
                  "commonMistakes": "Common implementation bugs or off-by-one pitfalls",
                  "revisionSummary": "30-60 second pre-interview summary",
                  "relatedPatterns": "Related problem archetypes using similar techniques",
                  "suggestedTopics": ["Array of 1-4 matching topic names from: Arrays, Strings, Hashing, Two Pointers, Sliding Window, Prefix Sum, Binary Search, Sorting, Linked Lists, Stacks, Queues, Recursion, Backtracking, Trees, Binary Search Trees, Heaps, Graphs, BFS, DFS, Greedy, Dynamic Programming, Tries, Bit Manipulation, Union Find, Monotonic Stack, Topological Sorting, Shortest Path, Intervals, Matrix, Mathematics"]
                }
                """.formatted(
                problem.getTitle(),
                problem.getTitleSlug(),
                problem.getDifficulty(),
                submission.getLanguage(),
                submission.getLanguage(),
                submission.getSourceCode()
        );
    }
}
