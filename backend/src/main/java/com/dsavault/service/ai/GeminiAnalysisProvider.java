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

import java.nio.charset.StandardCharsets;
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
            @Value("${app.gemini.default-model:gemini-3.5-flash-lite}") String defaultModel,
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
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    private static RestClient.Builder defaultRestClientBuilder() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(8_000);
        requestFactory.setReadTimeout(25_000);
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
        try {
            return invokeGeminiWithRetries(problem, submission, effectiveKey, chosenModel);
        } catch (ApiException e) {
            if (!"gemini-3.5-flash-lite".equals(chosenModel)
                    && (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS || e.getStatus() == HttpStatus.BAD_GATEWAY)
                    && (e.getMessage() != null && (e.getMessage().contains("429") || e.getMessage().contains("503")))) {
                log.warn("Model {} hit {} limit/demand; falling back to gemini-3.5-flash-lite for {}",
                        chosenModel, e.getStatus().value(), problem.getTitleSlug());
                return invokeGeminiWithRetries(problem, submission, effectiveKey, "gemini-3.5-flash-lite");
            }
            throw e;
        }
    }

    private StructuredAnalysisResult invokeGeminiWithRetries(
            Problem problem, Submission submission, String effectiveKey, String chosenModel) {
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
                RawHttpResponse httpRes = restClient.post()
                        .uri(url)
                        .body(body)
                        .exchange((req, res) -> new RawHttpResponse(
                                res.getStatusCode().value(),
                                res.getHeaders(),
                                res.getHeaders().getContentType(),
                                res.getBody().readAllBytes()
                        ));

                int status = httpRes.statusCode();
                String ctStr = httpRes.contentType() != null ? httpRes.contentType().toString() : "unknown";
                String bodyPreview = safeBodyPreview(httpRes.body(), effectiveKey, 400);

                if (status < 200 || status >= 300) {
                    if (status == 429) {
                        log.warn("Gemini rate limited (429, Content-Type={}) on attempt {}/{} for {}: {}",
                                ctStr, attempt, maxRetries, problem.getTitleSlug(), bodyPreview);
                        if (bodyPreview.contains("limit: 0")) {
                            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                                    "Gemini quota limit is 0 for model " + chosenModel + " (HTTP 429): " + bodyPreview);
                        }
                        lastError = new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                                "Gemini rate limited (429, Content-Type=" + ctStr + "): " + bodyPreview);
                        sleepBeforeRetry(attempt, httpRes.headers());
                        continue;
                    }
                    if (status >= 500) {
                        log.warn("Gemini transient HTTP {} (Content-Type={}) on attempt {}/{} for {}: {}",
                                status, ctStr, attempt, maxRetries, problem.getTitleSlug(), bodyPreview);
                        lastError = new ApiException(HttpStatus.BAD_GATEWAY,
                                "Gemini API error (" + status + ", Content-Type=" + ctStr + "): " + bodyPreview);
                        sleepBeforeRetry(attempt, httpRes.headers());
                        continue;
                    }
                    log.warn("Gemini non-retryable HTTP {} (Content-Type={}) for {}: {}",
                            status, ctStr, problem.getTitleSlug(), bodyPreview);
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Gemini API error (" + status + ", Content-Type=" + ctStr + "): " + bodyPreview);
                }

                if (httpRes.body() == null || httpRes.body().length == 0) {
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Empty response from Gemini API (HTTP " + status + ", Content-Type=" + ctStr + ")");
                }

                if (httpRes.contentType() != null
                        && MediaType.APPLICATION_OCTET_STREAM.isCompatibleWith(httpRes.contentType())
                        && !looksLikeJson(httpRes.body())) {
                    log.warn("Gemini returned binary application/octet-stream (HTTP {}, {} bytes) for {}: {}",
                            status, httpRes.body().length, problem.getTitleSlug(), bodyPreview);
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Unexpected binary response from Gemini API (HTTP " + status + ", Content-Type=" + ctStr
                                    + ", bytes=" + httpRes.body().length + "): " + bodyPreview);
                }

                JsonNode response;
                try {
                    response = objectMapper.readTree(httpRes.body());
                } catch (Exception parseEx) {
                    log.warn("Gemini returned invalid JSON (HTTP {}, Content-Type={}) for {}: {}",
                            status, ctStr, problem.getTitleSlug(), bodyPreview);
                    throw new ApiException(HttpStatus.BAD_GATEWAY,
                            "Invalid JSON from Gemini API (HTTP " + status + ", Content-Type=" + ctStr + "): " + bodyPreview);
                }

                String rawJson = extractCandidateText(response);
                UsageMetadata usage = extractUsageMetadata(response);
                return parseStructuredResult(rawJson, usage);
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                lastError = e;
                String sanitized = sanitizeError(e.getMessage(), effectiveKey);
                log.warn("Gemini API transport error on attempt {}/{} for {}: {}", attempt, maxRetries, problem.getTitleSlug(), sanitized);
                sleepBeforeRetry(attempt, null);
            }
        }
        if (lastError instanceof ApiException apiEx && apiEx.getStatus() == HttpStatus.TOO_MANY_REQUESTS) {
            throw apiEx;
        }
        String finalMessage = lastError != null ? sanitizeError(lastError.getMessage(), effectiveKey) : "unknown";
        throw new ApiException(HttpStatus.BAD_GATEWAY,
                "Gemini API failed after " + maxRetries + " attempts: " + finalMessage);
    }

    private record RawHttpResponse(int statusCode, HttpHeaders headers, MediaType contentType, byte[] body) {}

    private boolean looksLikeJson(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return false;
        int i = 0;
        while (i < bytes.length && Character.isWhitespace(bytes[i] & 0xFF)) {
            i++;
        }
        if (i >= bytes.length) return false;
        byte first = bytes[i];
        if (first != '{' && first != '[') return false;
        for (int j = 0; j < Math.min(bytes.length, 256); j++) {
            if (bytes[j] == 0) return false;
        }
        return true;
    }

    private String safeBodyPreview(byte[] bytes, String key, int maxChars) {
        if (bytes == null || bytes.length == 0) return "[no body]";
        int len = Math.min(bytes.length, maxChars * 2);
        String raw = new String(bytes, 0, len, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder(Math.min(raw.length(), maxChars));
        for (int i = 0; i < raw.length() && sb.length() < maxChars; i++) {
            char ch = raw.charAt(i);
            sb.append((ch >= 0x20 && ch != 0x7F) || ch == '\n' || ch == '\r' || ch == '\t' ? ch : '.');
        }
        String preview = sanitizeError(sb.toString().trim(), key);
        if (bytes.length > maxChars) {
            preview += "...";
        }
        return preview.isEmpty() ? "[binary " + bytes.length + " bytes]" : preview;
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
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Analysis stopped by user");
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

    private String escapeInvalidJsonBackslashes(String input) {
        StringBuilder sb = new StringBuilder(input.length() + 16);
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (i + 1 >= input.length()) {
                sb.append("\\\\");
                continue;
            }
            char next = input.charAt(i + 1);
            boolean validEscape = next == '"' || next == '\\' || next == '/'
                    || next == 'b' || next == 'f' || next == 'n' || next == 'r' || next == 't';
            if (!validEscape && next == 'u' && i + 5 < input.length()) {
                validEscape = isHex(input.charAt(i + 2)) && isHex(input.charAt(i + 3))
                        && isHex(input.charAt(i + 4)) && isHex(input.charAt(i + 5));
            }
            if (validEscape) {
                sb.append('\\').append(next);
            } else {
                sb.append("\\\\").append(next);
            }
            i++;
        }
        return sb.toString();
    }

    private boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private StructuredAnalysisResult parseStructuredResult(String rawJson, UsageMetadata usage) {
        try {
            String cleaned = rawJson.trim();
            int firstBrace = cleaned.indexOf('{');
            int lastBrace = cleaned.lastIndexOf('}');
            if (firstBrace >= 0 && lastBrace > firstBrace) {
                cleaned = cleaned.substring(firstBrace, lastBrace + 1);
            }
            cleaned = escapeInvalidJsonBackslashes(cleaned);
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
                    node.hasNonNull("isOptimal") ? node.get("isOptimal").asBoolean() : null,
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
                6. Write plain text only — do NOT use LaTeX or Markdown math delimiters like $...$ or $$...$$ (write O(N), k <= 1, (Y) directly without $ signs).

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
                  "stepByStep": "Numbered step-by-step execution stages of this code, each step on its own line separated by \\n (e.g. 1. ...\\n2. ...)",
                  "whyItWorks": "Reasoning/invariant behind why this algorithm is correct",
                  "bruteForce": "Straightforward brute force alternative and its complexity",
                  "isOptimal": true,
                  "optimizedApproach": "If isOptimal is true, write ONLY \"Optimal\". If isOptimal is false, give a clear, well-structured explanation of the optimal approach: (1) why the current code is suboptimal, (2) the optimal algorithm/technique and key intuition, and (3) step-by-step how it works with its optimal time and space complexity.",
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
