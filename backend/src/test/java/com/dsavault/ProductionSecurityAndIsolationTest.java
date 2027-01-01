package com.dsavault;

import com.dsavault.domain.entity.User;
import com.dsavault.dto.AuthDto.ApiTokenResponse;
import com.dsavault.dto.AuthDto.AuthResponse;
import com.dsavault.dto.AuthDto.RegisterRequest;
import com.dsavault.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.auth.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductionSecurityAndIsolationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @Test
    void enforcesAuthAndRejectsInvalidOrExpiredJwts() throws Exception {
        mockMvc.perform(get("/api/v1/auth/mode"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.authEnabled").value(true));

        // Unauthenticated requests to protected endpoints must be rejected
        mockMvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/problems")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/dashboard")).andExpect(status().isUnauthorized());

        // Invalid JWT rejected
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        // Expired JWT rejected
        String expiredJwt = Jwts.builder()
                .subject("00000000-0000-0000-0000-000000000001")
                .issuedAt(new Date(System.currentTimeMillis() - 100_000))
                .expiration(new Date(System.currentTimeMillis() - 10_000))
                .signWith(Keys.hmacShaKeyFor("test-secret-key-at-least-32-bytes-long-for-hs256-testing".getBytes(StandardCharsets.UTF_8)))
                .compact();
        mockMvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + expiredJwt))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesStrictMultiUserIsolationAndBcryptHashing() throws Exception {
        // Register User A
        MvcResult regA = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("User A", "user_a", "usera@audit.local", "PasswordA123!", "PasswordA123!"))))
                .andExpect(status().isOk())
                .andReturn();
        AuthResponse authA = objectMapper.readValue(regA.getResponse().getContentAsString(), AuthResponse.class);

        User storedA = userRepository.findByEmail("usera@audit.local").orElseThrow();
        assertThat(storedA.getPasswordHash()).startsWith("$2");
        assertThat(storedA.getPasswordHash()).doesNotContain("PasswordA123!");

        // Register User B
        MvcResult regB = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("User B", "user_b", "userb@audit.local", "PasswordB123!", "PasswordB123!"))))
                .andExpect(status().isOk())
                .andReturn();
        AuthResponse authB = objectMapper.readValue(regB.getResponse().getContentAsString(), AuthResponse.class);

        // User A imports a problem + Java code + personal note
        String batchJson = """
                {
                  "username": "userA_lc",
                  "finalBatch": true,
                  "submissions": [
                    {
                      "leetcodeId": 1,
                      "title": "Two Sum",
                      "titleSlug": "two-sum",
                      "difficulty": "Easy",
                      "leetcodeSubmissionId": "audit-sub-a-1",
                      "language": "java",
                      "status": "Accepted",
                      "sourceCode": "class Solution { public int[] twoSum(int[] a, int t) { return new int[]{0,1}; } }",
                      "topicTags": ["Arrays", "Hashing"]
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/v1/import/extension-batch")
                        .header("Authorization", "Bearer " + authA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchJson))
                .andExpect(status().isOk());

        MvcResult listA = mockMvc.perform(get("/api/v1/problems")
                        .header("Authorization", "Bearer " + authA.token()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode listAJson = objectMapper.readTree(listA.getResponse().getContentAsString());
        String problemIdA = listAJson.path("content").get(0).path("id").asText();

        mockMvc.perform(put("/api/v1/problems/" + problemIdA + "/notes")
                        .header("Authorization", "Bearer " + authA.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"User A secret note\"}"))
                .andExpect(status().isNoContent());

        // User B must see 0 problems and 0 dashboard items
        mockMvc.perform(get("/api/v1/problems")
                        .header("Authorization", "Bearer " + authB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/v1/dashboard")
                        .header("Authorization", "Bearer " + authB.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUniqueProblems").value(0));

        // User B attempting to access or mutate User A's problem/notes/revision/analysis/PDF must fail
        mockMvc.perform(get("/api/v1/problems/" + problemIdA)
                        .header("Authorization", "Bearer " + authB.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/problems/" + problemIdA + "/notes")
                        .header("Authorization", "Bearer " + authB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Hacked\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/problems/" + problemIdA + "/revision")
                        .header("Authorization", "Bearer " + authB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"revisionStatus\":\"MASTERED\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/api/v1/problems/" + problemIdA + "/analysis")
                        .header("Authorization", "Bearer " + authB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"intuition\":\"Hacked\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/export/pdf")
                        .header("Authorization", "Bearer " + authB.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"SELECTED_PROBLEMS\",\"problemIds\":[\"" + problemIdA + "\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verifiesLeetCodeOriginCorsAndXVaultTokenBatchSyncAndIdempotency() throws Exception {
        // 1. CORS preflight from https://leetcode.com must succeed for bookmarklet endpoints
        mockMvc.perform(options("/api/v1/import/extension-batch")
                        .header("Origin", "https://leetcode.com")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-vault-token"))
                .andExpect(status().isOk());

        // 2. Register user and generate X-Vault-Token
        MvcResult reg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegisterRequest("Bookmarklet User", "bm_user_audit", "bm@audit.local", "Password123!", "Password123!"))))
                .andExpect(status().isOk())
                .andReturn();
        AuthResponse auth = objectMapper.readValue(reg.getResponse().getContentAsString(), AuthResponse.class);

        MvcResult tokRes = mockMvc.perform(post("/api/v1/me/extension-token")
                        .header("Authorization", "Bearer " + auth.token()))
                .andExpect(status().isOk())
                .andReturn();
        ApiTokenResponse vaultToken = objectMapper.readValue(tokRes.getResponse().getContentAsString(), ApiTokenResponse.class);

        // 3. Stage B via X-Vault-Token
        String stageBJson = """
                {
                  "username": "bm_user",
                  "profileTotalSolved": 2,
                  "problems": [
                    { "leetcodeId": 1, "title": "Two Sum", "titleSlug": "two-sum", "difficulty": "Easy", "topicTags": ["Arrays"] },
                    { "leetcodeId": 22, "title": "Generate Parentheses", "titleSlug": "generate-parentheses", "difficulty": "Medium", "topicTags": ["Backtracking"] }
                  ]
                }
                """;
        MvcResult stageBRes = mockMvc.perform(post("/api/v1/import/extension-problems")
                        .header("Origin", "https://leetcode.com")
                        .header("X-Vault-Token", vaultToken.apiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stageBJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.problemsImported").value(2))
                .andReturn();
        String jobId = objectMapper.readTree(stageBRes.getResponse().getContentAsString()).path("id").asText();

        // 4. Batch 1 with 2 accepted submissions for same problem + retry duplicate batch
        String batch1 = """
                {
                  "username": "bm_user",
                  "importJobId": "%s",
                  "finalBatch": false,
                  "totalSubmissionsDiscovered": 3,
                  "submissions": [
                    { "leetcodeId": 1, "title": "Two Sum", "titleSlug": "two-sum", "difficulty": "Easy", "leetcodeSubmissionId": "bm-sub-1", "language": "java", "status": "Accepted", "sourceCode": "class Solution { /* v1 */ }", "submittedAtEpochSeconds": 1700000000 },
                    { "leetcodeId": 1, "title": "Two Sum", "titleSlug": "two-sum", "difficulty": "Easy", "leetcodeSubmissionId": "bm-sub-2", "language": "java", "status": "Accepted", "sourceCode": "class Solution { /* v2 */ }", "submittedAtEpochSeconds": 1700000100 }
                  ]
                }
                """.formatted(jobId);

        mockMvc.perform(post("/api/v1/import/extension-batch")
                        .header("Origin", "https://leetcode.com")
                        .header("X-Vault-Token", vaultToken.apiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batch1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codesExtracted").value(2));

        // 5. Verify existing-submission-ids returns bm-sub-1 & bm-sub-2
        mockMvc.perform(get("/api/v1/import/existing-submission-ids")
                        .header("Origin", "https://leetcode.com")
                        .header("X-Vault-Token", vaultToken.apiToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissionIds.length()").value(2));

        // 6. Retry batch1 (idempotency check) and send final batch 2 for problem #22
        mockMvc.perform(post("/api/v1/import/extension-batch")
                        .header("Origin", "https://leetcode.com")
                        .header("X-Vault-Token", vaultToken.apiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batch1))
                .andExpect(status().isOk());

        String batch2 = """
                {
                  "username": "bm_user",
                  "importJobId": "%s",
                  "finalBatch": true,
                  "totalSubmissionsDiscovered": 3,
                  "submissions": [
                    { "leetcodeId": 22, "title": "Generate Parentheses", "titleSlug": "generate-parentheses", "difficulty": "Medium", "leetcodeSubmissionId": "bm-sub-3", "language": "java", "status": "Accepted", "sourceCode": "class Solution { /* gp */ }", "submittedAtEpochSeconds": 1700000200 }
                  ]
                }
                """.formatted(jobId);
        mockMvc.perform(post("/api/v1/import/extension-batch")
                        .header("Origin", "https://leetcode.com")
                        .header("X-Vault-Token", vaultToken.apiToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batch2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Confirm total unique problems = 2 (no duplicates)
        mockMvc.perform(get("/api/v1/problems")
                        .header("Authorization", "Bearer " + auth.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }
}
