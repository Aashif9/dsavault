package com.dsavault.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ImportDto {

    public record ProfileImportRequest(
            @NotBlank String usernameOrUrl
    ) {}

    public record DiscoveredProblemDto(
            Integer leetcodeId,
            @NotBlank String title,
            @NotBlank String titleSlug,
            String url,
            String difficulty,
            List<String> topicTags
    ) {}

    public record ExtensionProblemsRequest(
            String username,
            UUID importJobId,
            Integer profileTotalSolved,
            @NotEmpty @Valid List<DiscoveredProblemDto> problems
    ) {}

    public record ExtractedSubmissionDto(
            Integer leetcodeId,
            @NotBlank String title,
            @NotBlank String titleSlug,
            String url,
            String difficulty,
            @NotBlank String leetcodeSubmissionId,
            String language,
            String status,
            String runtime,
            String memory,
            String sourceCode,
            Long submittedAtEpochSeconds,
            List<String> topicTags
    ) {}

    public record ExtensionBatchRequest(
            String username,
            UUID importJobId,
            boolean finalBatch,
            Integer totalSubmissionsDiscovered,
            Integer totalAcceptedSubmissions,
            Integer totalJavaSubmissions,
            Integer skippedExistingCount,
            @Valid List<ExtractedSubmissionDto> submissions
    ) {}

    public record PublicProfileInfo(
            String username,
            String profileUrl,
            int totalSolved,
            int easySolved,
            int mediumSolved,
            int hardSolved,
            int totalAcceptedSubmissionsCount,
            List<ExtractedSubmissionDto> recentSubmissions
    ) {}

    public record StageSummary(
            String stageA,
            String stageB,
            String stageC,
            String stageD,
            String stageE,
            String stageF
    ) {}

    public record ImportJobResponse(
            UUID id,
            String leetcodeUsername,
            String sourceType,
            String status,
            boolean profileVerified,
            int profileTotalSolved,
            int problemsDiscovered,
            int problemsImported,
            int submissionsDiscovered,
            int acceptedSubmissions,
            int javaSubmissions,
            int codesExtracted,
            int analysesCompleted,
            int analysesFailed,
            int pendingAnalyses,
            StageSummary stages,
            String errorMessage,
            boolean requiresExtensionForHistory,
            String guidanceMessage,
            Instant startedAt,
            Instant completedAt
    ) {}

    public record LatestSubmissionRequest(
            String username,
            boolean analyzeWithAi,
            @jakarta.validation.Valid @jakarta.validation.constraints.NotNull ExtractedSubmissionDto submission
    ) {}

    public record LatestSubmissionResult(
            String status,
            boolean duplicateDetected,
            UUID problemId,
            UUID submissionId,
            String leetcodeSubmissionId,
            Integer leetcodeId,
            String title,
            String titleSlug,
            String language,
            boolean hasSourceCode,
            String analysisStatus,
            Instant synchronizedAt,
            String message
    ) {}
}
