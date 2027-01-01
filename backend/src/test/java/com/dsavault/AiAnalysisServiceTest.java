package com.dsavault;

import com.dsavault.domain.entity.CodeAnalysis;
import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.AnalysisStatus;
import com.dsavault.dto.AuthDto.RegisterRequest;
import com.dsavault.repository.ProblemRepository;
import com.dsavault.repository.SubmissionRepository;
import com.dsavault.repository.UserRepository;
import com.dsavault.security.JwtService;
import com.dsavault.service.UserService;
import com.dsavault.service.ai.AiAnalysisProvider;
import com.dsavault.service.ai.AiAnalysisProvider.StructuredAnalysisResult;
import com.dsavault.service.ai.AiAnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AiAnalysisServiceTest {

    @MockitoBean
    private AiAnalysisProvider aiProvider;

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private ProblemRepository problemRepository;
    @Autowired private SubmissionRepository submissionRepository;
    @Autowired private AiAnalysisService aiAnalysisService;

    @Test
    void analyzesSubmissionAndCachesByCodeHash() {
        var auth = userService.register(new RegisterRequest("Ai User", "ai_user", "ai@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        Problem p = new Problem();
        p.setUser(user);
        p.setTitle("Subarray Sum Equals K");
        p.setTitleSlug("subarray-sum-equals-k");
        p.setUrl("https://leetcode.com/problems/subarray-sum-equals-k/");
        p = problemRepository.save(p);

        String code = "class Solution { public int subarraySum(int[] nums, int k) { return 0; } }";
        Submission sub = new Submission();
        sub.setProblem(p);
        sub.setUser(user);
        sub.setLeetcodeSubmissionId("ai-sub-1");
        sub.setSourceCode(code);
        sub.setCodeHash(JwtService.sha256Hex(code));
        sub = submissionRepository.save(sub);

        when(aiProvider.analyze(any(), any(), anyString())).thenReturn(new StructuredAnalysisResult(
                false, "Count subarrays summing to k", "Prefix Sum + HashMap", "Frequency Map",
                "HashMap, int[]", "Prefix Sum", "Track running sum", "1. Accumulate sum", "Prefix difference equals k",
                "O(N^2) nested loops", "Already optimal O(N)", "O(N)", "Single pass", "O(N)", "Map size",
                "k=0, negative numbers", "Loop over nums", "Forgetting map.put(0, 1)", "Prefix sum + map",
                "Continuous Subarray Sum", List.of("Prefix Sum", "Hashing")
        ));

        CodeAnalysis queued = aiAnalysisService.enqueueSubmissionAnalysis(sub, false);
        CodeAnalysis completed = aiAnalysisService.processAnalysisSync(queued.getId(), "gemini-2.5-flash", null);

        assertThat(completed.getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThat(completed.getDsaPattern()).isEqualTo("Prefix Sum");
        assertThat(completed.getTimeComplexity()).isEqualTo("O(N)");

        // Missing source code should be flagged NEEDS_REVIEW
        Submission emptySub = new Submission();
        emptySub.setProblem(p);
        emptySub.setUser(user);
        emptySub.setLeetcodeSubmissionId("ai-sub-empty");
        emptySub = submissionRepository.save(emptySub);

        CodeAnalysis emptyAnalysis = aiAnalysisService.enqueueSubmissionAnalysis(emptySub, false);
        assertThat(emptyAnalysis.getStatus()).isEqualTo(AnalysisStatus.NEEDS_REVIEW);
    }
}
