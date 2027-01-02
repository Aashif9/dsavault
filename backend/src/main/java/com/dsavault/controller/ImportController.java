package com.dsavault.controller;

import com.dsavault.domain.entity.User;
import com.dsavault.dto.ImportDto.*;
import com.dsavault.service.ImportService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/import")
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    @PostMapping("/profile")
    public ResponseEntity<ImportJobResponse> startProfileImport(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ProfileImportRequest request) {
        return ResponseEntity.ok(importService.startProfileImport(user, request));
    }

    @PostMapping("/extension-problems")
    public ResponseEntity<ImportJobResponse> ingestExtensionProblems(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ExtensionProblemsRequest request) {
        return ResponseEntity.ok(importService.ingestExtensionProblems(user, request));
    }

    @PostMapping("/extension-batch")
    public ResponseEntity<ImportJobResponse> ingestExtensionBatch(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody ExtensionBatchRequest request) {
        return ResponseEntity.ok(importService.ingestExtensionBatch(user, request));
    }

    @GetMapping("/existing-submission-ids")
    public ResponseEntity<Map<String, List<String>>> getExistingSubmissionIds(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(Map.of("submissionIds", importService.getExistingExtractedSubmissionIds(user)));
    }

    @PostMapping(value = "/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportJobResponse> importFile(
            @AuthenticationPrincipal User user,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(importService.importFromFile(user, file));
    }

    @PostMapping("/latest-submission")
    public ResponseEntity<LatestSubmissionResult> importLatestSubmission(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody LatestSubmissionRequest request) {
        return ResponseEntity.ok(importService.importLatestSubmission(user, request));
    }

    @GetMapping("/latest-submission/status")
    public ResponseEntity<LatestSubmissionResult> getLatestSubmissionStatus(@AuthenticationPrincipal User user) {
        LatestSubmissionResult res = importService.getLatestSynchronizedStatus(user);
        return res != null ? ResponseEntity.ok(res) : ResponseEntity.noContent().build();
    }

    @PostMapping("/jobs/{jobId}/retry")
    public ResponseEntity<ImportJobResponse> retryFailed(
            @AuthenticationPrincipal User user,
            @PathVariable UUID jobId) {
        return ResponseEntity.ok(importService.retryFailedAnalyses(user, jobId));
    }

    @PostMapping("/retry-pending-ai")
    public ResponseEntity<Map<String, Object>> retryPendingAi(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(importService.retryAllPendingAnalyses(user));
    }

    @PostMapping("/stop-pending-ai")
    public ResponseEntity<Map<String, Object>> stopPendingAi(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(importService.stopAiAnalyses(user));
    }

    @GetMapping("/jobs")
    public ResponseEntity<List<ImportJobResponse>> history(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(importService.getImportHistory(user));
    }

    @GetMapping("/jobs/{jobId}")
    public ResponseEntity<ImportJobResponse> getJob(
            @AuthenticationPrincipal User user,
            @PathVariable UUID jobId) {
        return ResponseEntity.ok(importService.getImportJob(user, jobId));
    }
}
