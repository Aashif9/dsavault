package com.dsavault;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.auth.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void localVaultWorksWithoutLogin() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("local@dsavault.local"));

        // Ingest a problem with topicTags and verify /problems, /dashboard, /approaches do not hit LazyInitializationException
        String batchJson = """
                {
                  "username": "HYGywBxlEf",
                  "finalBatch": true,
                  "submissions": [
                    {
                      "leetcodeId": 1,
                      "title": "Two Sum",
                      "titleSlug": "two-sum",
                      "difficulty": "Easy",
                      "leetcodeSubmissionId": "e2e-sub-1",
                      "language": "java",
                      "status": "Accepted",
                      "sourceCode": "class Solution { public int[] twoSum(int[] a, int t) { return new int[]{0,1}; } }",
                      "topicTags": ["Arrays", "Hashing"]
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/v1/import/extension-batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchJson))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/problems?page=0&size=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Two Sum"))
                .andExpect(jsonPath("$.content[0].topics[0].name").exists());

        mockMvc.perform(get("/api/v1/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUniqueProblems").value(1));

        mockMvc.perform(get("/api/v1/approaches"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/me/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayName\":\"Aashish\",\"preferredAiModel\":\"gemini-2.5-flash\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Aashish"));
    }
}
