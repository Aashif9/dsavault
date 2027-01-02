package com.dsavault.service.ai;

import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.Difficulty;
import com.dsavault.exception.ApiException;
import com.dsavault.service.ai.AiAnalysisProvider.StructuredAnalysisResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiAnalysisProviderTest {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final String TEST_KEY = "test-secret-gemini-key";
    private static final String MODEL = "gemini-3.8-flash";
    private static final String EXPECTED_URL = BASE_URL + "/models/" + MODEL + ":generateContent?key=" + TEST_KEY;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Problem sampleProblem() {
        Problem p = new Problem();
        p.setTitle("Two Sum");
        p.setTitleSlug("two-sum");
        p.setDifficulty(Difficulty.EASY);
        return p;
    }

    private Submission sampleSubmission() {
        Submission s = new Submission();
        s.setUser(new User());
        s.setLanguage("java");
        s.setSourceCode("class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0,1}; } }");
        return s;
    }

    private String geminiSuccessBody(boolean includeUsage) {
        String candidateJson = """
                {
                  "incompleteOrAmbiguous": false,
                  "problemUnderstanding": "Find two indices summing to target",
                  "detectedApproach": "Hash Map",
                  "secondaryTechnique": "",
                  "dataStructuresUsed": "HashMap",
                  "dsaPattern": "Hashing",
                  "intuition": "Store complements",
                  "stepByStep": "1. Iterate",
                  "whyItWorks": "Lookup is O(1)",
                  "bruteForce": "O(N^2)",
                  "isOptimal": true,
                  "optimizedApproach": "Optimal",
                  "timeComplexity": "O(N)",
                  "timeComplexityExplanation": "Single pass",
                  "spaceComplexity": "O(N)",
                  "spaceComplexityExplanation": "Map storage",
                  "edgeCases": "Negative numbers",
                  "codeWalkthrough": "Loop",
                  "commonMistakes": "Using same index twice",
                  "revisionSummary": "Complement map",
                  "relatedPatterns": "3Sum",
                  "suggestedTopics": ["Hashing", "Arrays"]
                }
                """;
        String usageBlock = includeUsage
                ? """
                  , "usageMetadata": {
                    "promptTokenCount": 315,
                    "candidatesTokenCount": 198,
                    "totalTokenCount": 513
                  }
                  """
                : "";
        try {
            String escapedText = objectMapper.writeValueAsString(candidateJson);
            return """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              { "text": %s }
                            ]
                          }
                        }
                      ]%s
                    }
                    """.formatted(escapedText, usageBlock);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void extractsUsageMetadataFromGeminiResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(geminiSuccessBody(true), MediaType.APPLICATION_JSON));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 2);

        StructuredAnalysisResult result = provider.analyze(sampleProblem(), sampleSubmission(), MODEL);

        server.verify();
        assertThat(result.detectedApproach()).isEqualTo("Hash Map");
        assertThat(result.isOptimal()).isTrue();
        assertThat(result.inputTokens()).isEqualTo(315);
        assertThat(result.outputTokens()).isEqualTo(198);
        assertThat(result.totalTokens()).isEqualTo(513);
    }

    @Test
    void leavesTokensNullWhenUsageMetadataMissing() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(geminiSuccessBody(false), MediaType.APPLICATION_JSON));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 2);

        StructuredAnalysisResult result = provider.analyze(sampleProblem(), sampleSubmission(), MODEL);

        server.verify();
        assertThat(result.inputTokens()).isNull();
        assertThat(result.outputTokens()).isNull();
        assertThat(result.totalTokens()).isNull();
    }

    @Test
    void retriesOnRateLimitAndSucceedsWithUsageMetadata() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(geminiSuccessBody(true), MediaType.APPLICATION_JSON));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 2);

        StructuredAnalysisResult result = provider.analyze(sampleProblem(), sampleSubmission(), MODEL);

        server.verify();
        assertThat(result.inputTokens()).isEqualTo(315);
        assertThat(result.outputTokens()).isEqualTo(198);
        assertThat(result.totalTokens()).isEqualTo(513);
    }

    @Test
    void failsFastOnUnauthorizedAndSanitizesApiKey() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("Invalid key: " + TEST_KEY));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 3);

        assertThatThrownBy(() -> provider.analyze(sampleProblem(), sampleSubmission(), MODEL))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(apiEx.getMessage()).doesNotContain(TEST_KEY);
                });

        server.verify();
    }

    @Test
    void failsFastOnNotFound404WithoutRetrying() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).body("Model not found"));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 3);

        assertThatThrownBy(() -> provider.analyze(sampleProblem(), sampleSubmission(), MODEL))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(apiEx.getMessage()).contains("404");
                });

        server.verify();
    }

    @Test
    void failsFastOnBadRequest400WithoutRetrying() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).body("Invalid payload"));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 3);

        assertThatThrownBy(() -> provider.analyze(sampleProblem(), sampleSubmission(), MODEL))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(apiEx.getMessage()).contains("400");
                });

        server.verify();
    }

    @Test
    void retriesOnTransient5xxAndSucceedsWithUsageMetadata() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(geminiSuccessBody(true), MediaType.APPLICATION_JSON));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 2);

        StructuredAnalysisResult result = provider.analyze(sampleProblem(), sampleSubmission(), MODEL);

        server.verify();
        assertThat(result.inputTokens()).isEqualTo(315);
        assertThat(result.outputTokens()).isEqualTo(198);
        assertThat(result.totalTokens()).isEqualTo(513);
    }

    @Test
    void throwsServiceUnavailableWhenApiKeyMissing() {
        RestClient.Builder builder = RestClient.builder();
        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, "", BASE_URL, MODEL, 120, 2);

        assertThatThrownBy(() -> provider.analyze(sampleProblem(), sampleSubmission(), MODEL))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void failsFastOnBinaryOctetStreamWithoutRetrying() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        byte[] binaryPayload = new byte[]{0x1F, (byte) 0x8B, 0x08, 0x00, 0x00, 0x01};
        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .body(binaryPayload));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 3);

        assertThatThrownBy(() -> provider.analyze(sampleProblem(), sampleSubmission(), MODEL))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(apiEx.getMessage()).contains("application/octet-stream");
                });

        server.verify();
    }

    @Test
    void failsFastOnQuotaExhausted429LimitZero() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"code\":429,\"message\":\"Quota exceeded for metric, limit: 0\"}}"));

        // Expect fallback attempt to gemini-3.5-flash-lite
        server.expect(requestTo(BASE_URL + "/models/gemini-3.5-flash-lite:generateContent?key=" + TEST_KEY))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(geminiSuccessBody(true), MediaType.APPLICATION_JSON));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 3);

        StructuredAnalysisResult result = provider.analyze(sampleProblem(), sampleSubmission(), MODEL);

        server.verify();
        assertThat(result.inputTokens()).isEqualTo(315);
        assertThat(result.outputTokens()).isEqualTo(198);
    }

    @Test
    void parsesValidAndInvalidLatexBackslashesInCandidateJson() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        String candidateWithBackslashes = "{\"incompleteOrAmbiguous\":false,\"problemUnderstanding\":\"Check i \\\\leq n and \\leq k\",\"detectedApproach\":\"Simulation\",\"secondaryTechnique\":\"\",\"dataStructuresUsed\":\"int[]\",\"dsaPattern\":\"Arrays\",\"intuition\":\"Iterate k times\",\"stepByStep\":\"1. Loop\",\"whyItWorks\":\"Updates\",\"bruteForce\":\"Same\",\"optimizedApproach\":\"Optimal\",\"timeComplexity\":\"O(N*K)\",\"timeComplexityExplanation\":\"Nested loop\",\"spaceComplexity\":\"O(N)\",\"spaceComplexityExplanation\":\"Copy array\",\"edgeCases\":\"k=0\",\"codeWalkthrough\":\"Loop\",\"commonMistakes\":\"None\",\"revisionSummary\":\"Simulate\",\"relatedPatterns\":\"Arrays\",\"suggestedTopics\":[\"Arrays\"]}";
        String body = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                + objectMapper.writeValueAsString(candidateWithBackslashes)
                + "}]}}]}";

        server.expect(requestTo(EXPECTED_URL))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        GeminiAnalysisProvider provider = new GeminiAnalysisProvider(
                objectMapper, builder, TEST_KEY, BASE_URL, MODEL, 120, 2);

        StructuredAnalysisResult result = provider.analyze(sampleProblem(), sampleSubmission(), MODEL);

        server.verify();
        assertThat(result.detectedApproach()).isEqualTo("Simulation");
        assertThat(result.problemUnderstanding()).contains("leq");
    }
}
