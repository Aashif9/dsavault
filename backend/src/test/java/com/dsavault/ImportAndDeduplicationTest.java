package com.dsavault;

import com.dsavault.domain.entity.CodeAnalysis;
import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.AnalysisStatus;
import com.dsavault.dto.AuthDto.RegisterRequest;
import com.dsavault.dto.ImportDto.DiscoveredProblemDto;
import com.dsavault.dto.ImportDto.ExtensionBatchRequest;
import com.dsavault.dto.ImportDto.ExtensionProblemsRequest;
import com.dsavault.dto.ImportDto.ExtractedSubmissionDto;
import com.dsavault.dto.ImportDto.LatestSubmissionRequest;
import com.dsavault.dto.ImportDto.ProfileImportRequest;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.CodeAnalysisRepository;
import com.dsavault.repository.ImportJobRepository;
import com.dsavault.repository.ProblemRepository;
import com.dsavault.repository.SubmissionRepository;
import com.dsavault.repository.UserRepository;
import com.dsavault.service.ImportService;
import com.dsavault.service.LeetCodeClient;
import com.dsavault.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ImportAndDeduplicationTest {

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private ImportService importService;
    @Autowired private ProblemRepository problemRepository;
    @Autowired private SubmissionRepository submissionRepository;
    @Autowired private CodeAnalysisRepository codeAnalysisRepository;
    @Autowired private ImportJobRepository importJobRepository;
    @Autowired private LeetCodeClient leetCodeClient;

    @Test
    void extractsUsernameAndRejectsInvalidUrls() {
        assertThat(leetCodeClient.extractUsername("https://leetcode.com/u/aashish_dev/")).isEqualTo("aashish_dev");
        assertThat(leetCodeClient.extractUsername("neal_wu")).isEqualTo("neal_wu");
        assertThatThrownBy(() -> leetCodeClient.extractUsername("https://leetcode.com/"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void deduplicatesProblemsAndSubmissionsAndSelectsLatestJavaPrimary() {
        var auth = userService.register(new RegisterRequest("Importer", "importer_user", "import@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        String javaCodeV1 = "class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0,1}; } }";
        String javaCodeV2 = "class Solution { public int[] twoSum(int[] nums, int target) { Map<Integer,Integer> m = new HashMap<>(); return new int[]{0,1}; } }";

        var batch1 = new ExtensionBatchRequest("importer", null, false, 3, 3, 2, 0, List.of(
                new ExtractedSubmissionDto(1, "Two Sum", "two-sum", null, "Easy", "sub-100", "java", "Accepted", "2 ms", "44 MB", javaCodeV1, 1700000000L, List.of("Arrays", "Hashing")),
                new ExtractedSubmissionDto(1, "Two Sum", "two-sum", null, "Easy", "sub-101", "python3", "Accepted", "40 ms", "18 MB", "def twoSum(): pass", 1700000100L, List.of()),
                new ExtractedSubmissionDto(1, "Two Sum", "two-sum", null, "Easy", "sub-102", "java", "Accepted", "1 ms", "43 MB", javaCodeV2, 1700000200L, List.of())
        ));

        importService.ingestExtensionBatch(user, batch1);
        // Re-import duplicate batch
        importService.ingestExtensionBatch(user, batch1);

        List<Problem> problems = problemRepository.findByUserId(user.getId());
        assertThat(problems).hasSize(1);

        Problem twoSum = problems.get(0);
        List<Submission> subs = submissionRepository.findByProblemIdOrderBySubmittedAtDesc(twoSum.getId());
        assertThat(subs).hasSize(3);

        Submission primary = submissionRepository.findById(twoSum.getPrimarySubmissionId()).orElseThrow();
        assertThat(primary.getLeetcodeSubmissionId()).isEqualTo("sub-102");
        assertThat(primary.getSourceCode()).isEqualTo(javaCodeV2);
    }

    @Test
    void importsJsonFileFallback() {
        var auth = userService.register(new RegisterRequest("FileUser", "file_user", "file@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        String json = """
                [
                  {
                    "leetcodeId": 560,
                    "title": "Subarray Sum Equals K",
                    "titleSlug": "subarray-sum-equals-k",
                    "difficulty": "Medium",
                    "submissionId": "sub-560",
                    "language": "java",
                    "status": "Accepted",
                    "sourceCode": "class Solution { public int subarraySum(int[] nums, int k) { return 0; } }"
                  }
                ]
                """;
        MockMultipartFile file = new MockMultipartFile("file", "export.json", "application/json", json.getBytes(StandardCharsets.UTF_8));
        var job = importService.importFromFile(user, file);
        assertThat(job.problemsDiscovered()).isEqualTo(1);
        assertThat(job.codesExtracted()).isEqualTo(1);
        assertThat(importService.getExistingExtractedSubmissionIds(user)).contains("sub-560");
    }

    @Test
    void verifiesActualProfileHYGywBxlEfAndStagesIncompleteHistory() {
        var auth = userService.register(new RegisterRequest("HYG", "hyg_user", "hyg@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        var job = importService.startProfileImport(user, new ProfileImportRequest("https://leetcode.com/u/HYGywBxlEf/"));
        assertThat(job.profileVerified()).isTrue();
        assertThat(job.profileTotalSolved()).isGreaterThanOrEqualTo(118);
        assertThat(job.problemsDiscovered()).isGreaterThan(0);
        assertThat(job.stages().stageA()).isEqualTo("COMPLETED");
        assertThat(job.stages().stageB()).isEqualTo("INCOMPLETE");
        assertThat(job.stages().stageC()).isEqualTo("PENDING_EXTENSION");

        // Simulate Stage B from extension
        var stageB = importService.ingestExtensionProblems(user, new ExtensionProblemsRequest(
                "HYGywBxlEf", job.id(), job.profileTotalSolved(),
                List.of(new DiscoveredProblemDto(151, "Reverse Words in a String", "reverse-words-in-a-string", null, "Medium", List.of("Strings", "Two Pointers")))
        ));
        assertThat(stageB.problemsImported()).isGreaterThan(0);
    }

    @Test
    void extractsLatestSubmissionOnceDetectsDuplicatesAndPreservesExistingCodeAndAi() {
        var auth = userService.register(new RegisterRequest("LatestUser", "latest_user", "latest@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();
        long initialJobs = importJobRepository.findByUserIdOrderByStartedAtDesc(user.getId()).size();

        // 1. Extract a brand-new accepted Java submission (Save Code Only -> NOT_ANALYZED)
        var sub1Dto = new ExtractedSubmissionDto(
                200, "Number of Islands", "number-of-islands", null, "Medium",
                "latest-sub-1", "java", "Accepted", "3 ms", "49 MB",
                "class Solution { public int numIslands(char[][] g) { return 1; } }",
                1700001000L, List.of("Graphs", "DFS")
        );
        var res1 = importService.importLatestSubmission(user, new LatestSubmissionRequest("latest_u", false, sub1Dto));
        assertThat(res1.status()).isEqualTo("IMPORTED");
        assertThat(res1.duplicateDetected()).isFalse();
        assertThat(res1.hasSourceCode()).isTrue();
        assertThat(res1.analysisStatus()).isEqualTo("NOT_ANALYZED");

        // Attach an existing AI explanation to sub1 to verify it is preserved
        Submission savedSub1 = submissionRepository.findById(res1.submissionId()).orElseThrow();
        CodeAnalysis existingAi = new CodeAnalysis();
        existingAi.setSubmission(savedSub1);
        existingAi.setProblem(savedSub1.getProblem());
        existingAi.setStatus(AnalysisStatus.COMPLETED);
        existingAi.setIntuition("Existing DFS flood fill explanation");
        codeAnalysisRepository.save(existingAi);

        // 2. Extract the exact same submission again -> Already synchronized, no duplicate
        var resDup = importService.importLatestSubmission(user, new LatestSubmissionRequest("latest_u", false, sub1Dto));
        assertThat(resDup.status()).isEqualTo("ALREADY_SYNCHRONIZED");
        assertThat(resDup.duplicateDetected()).isTrue();
        assertThat(resDup.message()).isEqualTo("Already synchronized");
        assertThat(submissionRepository.findByProblemIdOrderBySubmittedAtDesc(res1.problemId())).hasSize(1);

        // 3. Extract a newer submission for the SAME existing problem -> preserves old code & AI
        var sub2Dto = new ExtractedSubmissionDto(
                200, "Number of Islands", "number-of-islands", null, "Medium",
                "latest-sub-2", "java", "Accepted", "2 ms", "48 MB",
                "class Solution { public int numIslands(char[][] g) { return 2; } }",
                1700002000L, List.of("Graphs", "BFS")
        );
        var res2 = importService.importLatestSubmission(user, new LatestSubmissionRequest("latest_u", false, sub2Dto));
        assertThat(res2.status()).isEqualTo("IMPORTED");
        assertThat(res2.problemId()).isEqualTo(res1.problemId());
        assertThat(submissionRepository.findByProblemIdOrderBySubmittedAtDesc(res1.problemId())).hasSize(2);

        // Confirm old code and AI explanation on sub1 are untouched
        Submission reloadedSub1 = submissionRepository.findById(res1.submissionId()).orElseThrow();
        assertThat(reloadedSub1.getSourceCode()).contains("return 1;");
        CodeAnalysis reloadedAi = codeAnalysisRepository.findFirstBySubmissionIdOrderByAnalysisVersionDesc(reloadedSub1.getId()).orElseThrow();
        assertThat(reloadedAi.getIntuition()).isEqualTo("Existing DFS flood fill explanation");

        // 4. Confirm no full historical import job was triggered
        assertThat(importJobRepository.findByUserIdOrderByStartedAtDesc(user.getId())).hasSize((int) initialJobs);
    }

    @Test
    void recoversMissingSourceCodeWithoutDuplicatesAndNeverOverwritesExistingValidCode() {
        var auth = userService.register(new RegisterRequest("RecoverUser", "recover_user", "recover@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        // 1. Seed a submission with missing source code + an existing valid submission
        var missingBatch = new ExtensionBatchRequest("rec_u", null, false, 2, 2, 2, 0, List.of(
                new ExtractedSubmissionDto(1, "Two Sum", "two-sum", null, "Easy", "rec-missing", "java", "Accepted", null, null, null, 1700000000L, List.of()),
                new ExtractedSubmissionDto(2, "Add Two Numbers", "add-two-numbers", null, "Medium", "rec-valid", "java", "Accepted", null, null, "class Solution { /* original */ }", 1700000100L, List.of())
        ));
        importService.ingestExtensionBatch(user, missingBatch);

        // Missing-code submission must NOT be in existing-submission-ids; valid one MUST be
        List<String> cachedIds = importService.getExistingExtractedSubmissionIds(user);
        assertThat(cachedIds).containsExactly("rec-valid");

        // 2. Recover missing source code & attempt overwrite of rec-valid
        var recoveryBatch = new ExtensionBatchRequest("rec_u", null, true, 2, 2, 2, 1, List.of(
                new ExtractedSubmissionDto(1, "Two Sum", "two-sum", null, "Easy", "rec-missing", "java", "Accepted", null, null, "class Solution { /* recovered */ }", 1700000000L, List.of()),
                new ExtractedSubmissionDto(2, "Add Two Numbers", "add-two-numbers", null, "Medium", "rec-valid", "java", "Accepted", null, null, "class Solution { /* OVERWRITE_ATTEMPT */ }", 1700000100L, List.of())
        ));
        var jobRes = importService.ingestExtensionBatch(user, recoveryBatch);
        assertThat(jobRes.codesExtracted()).isEqualTo(1);

        // Confirm rec-missing was updated in place (no duplicate) and rec-valid was NOT overwritten
        Submission recovered = submissionRepository.findByUserIdAndLeetcodeSubmissionId(user.getId(), "rec-missing").orElseThrow();
        assertThat(recovered.getSourceCode()).contains("/* recovered */");

        Submission untouched = submissionRepository.findByUserIdAndLeetcodeSubmissionId(user.getId(), "rec-valid").orElseThrow();
        assertThat(untouched.getSourceCode()).contains("/* original */");
        assertThat(submissionRepository.findByUserId(user.getId())).hasSize(2);
    }
}
