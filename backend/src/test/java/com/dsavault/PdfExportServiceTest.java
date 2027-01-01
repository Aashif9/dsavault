package com.dsavault;

import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.Difficulty;
import com.dsavault.dto.AuthDto.RegisterRequest;
import com.dsavault.repository.ProblemRepository;
import com.dsavault.repository.SubmissionRepository;
import com.dsavault.repository.UserRepository;
import com.dsavault.service.PdfExportService;
import com.dsavault.service.PdfExportService.ExportMode;
import com.dsavault.service.PdfExportService.PdfExportRequest;
import com.dsavault.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PdfExportServiceTest {

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private ProblemRepository problemRepository;
    @Autowired private SubmissionRepository submissionRepository;
    @Autowired private PdfExportService pdfExportService;

    @Test
    void generatesValidPdfHandbook() {
        var auth = userService.register(new RegisterRequest("Pdf User", "pdf_user", "pdf@example.com", "pass1234", "pass1234"));
        User user = userRepository.findByEmail(auth.user().email()).orElseThrow();

        Problem p = new Problem();
        p.setUser(user);
        p.setLeetcodeId(1);
        p.setTitle("Two Sum");
        p.setTitleSlug("two-sum");
        p.setUrl("https://leetcode.com/problems/two-sum/");
        p.setDifficulty(Difficulty.EASY);
        p = problemRepository.save(p);

        Submission sub = new Submission();
        sub.setProblem(p);
        sub.setUser(user);
        sub.setLeetcodeSubmissionId("pdf-sub-1");
        sub.setLanguage("java");
        sub.setSourceCode("class Solution { public int[] twoSum(int[] nums, int target) { return new int[]{0, 1}; } }");
        sub = submissionRepository.save(sub);

        p.setPrimarySubmissionId(sub.getId());
        problemRepository.save(p);

        byte[] pdf = pdfExportService.generatePdf(user, new PdfExportRequest(ExportMode.COMPLETE_HANDBOOK, null, null, List.of()));
        assertThat(pdf.length).isGreaterThan(1000);
        String header = new String(pdf, 0, 5, StandardCharsets.US_ASCII);
        assertThat(header).isEqualTo("%PDF-");
    }
}
