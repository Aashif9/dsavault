package com.dsavault;

import com.dsavault.domain.entity.CodeAnalysis;
import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.AnalysisStatus;
import com.dsavault.dto.AuthDto.RegisterRequest;
import com.dsavault.dto.ProblemDto.ProblemDetailDto;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.ProblemRepository;
import com.dsavault.repository.SubmissionRepository;
import com.dsavault.repository.UserRepository;
import com.dsavault.security.JwtService;
import com.dsavault.service.ProblemService;
import com.dsavault.service.UserService;
import com.dsavault.service.ai.AiAnalysisProvider;
import com.dsavault.service.ai.AiAnalysisProvider.StructuredAnalysisResult;
import com.dsavault.service.ai.AiAnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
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
    @Autowired private ProblemService problemService;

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
                "O(N^2) nested loops", true, "Optimal", "O(N)", "Single pass", "O(N)", "Map size",
                "k=0, negative numbers", "Loop over nums", "Forgetting map.put(0, 1)", "Prefix sum + map",
                "Continuous Subarray Sum", List.of("Prefix Sum", "Hashing"),
                412, 285, 697
        ));

        CodeAnalysis queued = aiAnalysisService.enqueueSubmissionAnalysis(sub, false);
        CodeAnalysis completed = aiAnalysisService.processAnalysisSync(queued.getId(), "gemini-3.8-flash", null);

        assertThat(completed.getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThat(completed.getDsaPattern()).isEqualTo("Prefix Sum");
        assertThat(completed.getIsOptimal()).isTrue();
        assertThat(completed.getTimeComplexity()).isEqualTo("O(N)");
        assertThat(completed.getInputTokens()).isEqualTo(412);
        assertThat(completed.getOutputTokens()).isEqualTo(285);
        assertThat(completed.getTotalTokens()).isEqualTo(697);

        ProblemDetailDto detail = problemService.getProblemDetail(user, p.getId());
        assertThat(detail.analysis()).isNotNull();
        assertThat(detail.analysis().inputTokens()).isEqualTo(412);
        assertThat(detail.analysis().outputTokens()).isEqualTo(285);
        assertThat(detail.analysis().totalTokens()).isEqualTo(697);

        // Cache hit by identical codeHash should reuse analysis with 0 provider tokens consumed
        Submission dupSub = new Submission();
        dupSub.setProblem(p);
        dupSub.setUser(user);
        dupSub.setLeetcodeSubmissionId("ai-sub-dup");
        dupSub.setSourceCode(code);
        dupSub.setCodeHash(JwtService.sha256Hex(code));
        dupSub = submissionRepository.save(dupSub);

        CodeAnalysis cachedCopy = aiAnalysisService.enqueueSubmissionAnalysis(dupSub, false);
        assertThat(cachedCopy.getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThat(cachedCopy.getInputTokens()).isZero();
        assertThat(cachedCopy.getOutputTokens()).isZero();
        assertThat(cachedCopy.getTotalTokens()).isZero();

        // Missing source code should be flagged NEEDS_REVIEW with null token usage
        Submission emptySub = new Submission();
        emptySub.setProblem(p);
        emptySub.setUser(user);
        emptySub.setLeetcodeSubmissionId("ai-sub-empty");
        emptySub = submissionRepository.save(emptySub);

        CodeAnalysis emptyAnalysis = aiAnalysisService.enqueueSubmissionAnalysis(emptySub, false);
        assertThat(emptyAnalysis.getStatus()).isEqualTo(AnalysisStatus.NEEDS_REVIEW);
        assertThat(emptyAnalysis.getInputTokens()).isNull();
        assertThat(emptyAnalysis.getOutputTokens()).isNull();
        assertThat(emptyAnalysis.getTotalTokens()).isNull();
    }

    @Test
    void providerFailureMarksFailedWithoutFabricatingTokens() {
        var auth = userService.register(new RegisterRequest("Fail User", "fail_user", "fail@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        Problem p = new Problem();
        p.setUser(user);
        p.setTitle("Two Sum");
        p.setTitleSlug("two-sum");
        p.setUrl("https://leetcode.com/problems/two-sum/");
        p = problemRepository.save(p);

        Submission sub = new Submission();
        sub.setProblem(p);
        sub.setUser(user);
        sub.setLeetcodeSubmissionId("fail-sub-1");
        sub.setSourceCode("class Solution { public int[] twoSum(int[] nums, int target) { return new int[0]; } }");
        sub.setCodeHash(JwtService.sha256Hex(sub.getSourceCode()));
        sub = submissionRepository.save(sub);

        when(aiProvider.analyze(any(), any(), anyString()))
                .thenThrow(new ApiException(HttpStatus.BAD_GATEWAY, "Gemini API failed after 3 attempts: 429 Too Many Requests"));

        CodeAnalysis queued = aiAnalysisService.enqueueSubmissionAnalysis(sub, false);
        CodeAnalysis failed = aiAnalysisService.processAnalysisSync(queued.getId(), "gemini-3.8-flash", null);

        assertThat(failed.getStatus()).isEqualTo(AnalysisStatus.FAILED);
        assertThat(failed.getErrorMessage()).contains("429 Too Many Requests");
        assertThat(failed.getInputTokens()).isNull();
        assertThat(failed.getOutputTokens()).isNull();
        assertThat(failed.getTotalTokens()).isNull();

        // Failed analyses remain retryable once provider succeeds
        doReturn(new StructuredAnalysisResult(
                false, "Find two indices summing to target", "Hash Map", "",
                "HashMap", "Hashing", "Store complements", "1. Loop", "O(1) lookup",
                "O(N^2)", true, "Optimal", "O(N)", "Single pass", "O(N)", "Map size",
                "Negatives", "Loop", "Same index", "Complement map", "3Sum",
                List.of("Hashing"), 210, 140, 350
        )).when(aiProvider).analyze(any(), any(), anyString());

        CodeAnalysis retried = aiAnalysisService.enqueueSubmissionAnalysis(sub, false);
        CodeAnalysis recovered = aiAnalysisService.processAnalysisSync(retried.getId(), "gemini-3.8-flash", null);

        assertThat(recovered.getStatus()).isEqualTo(AnalysisStatus.COMPLETED);
        assertThat(recovered.getInputTokens()).isEqualTo(210);
        assertThat(recovered.getOutputTokens()).isEqualTo(140);
        assertThat(recovered.getTotalTokens()).isEqualTo(350);
    }
}
