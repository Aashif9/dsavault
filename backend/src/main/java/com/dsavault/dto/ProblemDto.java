package com.dsavault.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class ProblemDto {

    public record TopicTagDto(
            UUID id,
            String name,
            String slug,
            String source
    ) {}

    public record SubmissionDto(
            UUID id,
            String leetcodeSubmissionId,
            String language,
            String status,
            String runtime,
            String memory,
            String sourceCode,
            Instant submittedAt
    ) {}

    public record CodeAnalysisDto(
            UUID id,
            UUID submissionId,
            String status,
            String aiModel,
            int analysisVersion,
            String problemUnderstanding,
            String detectedApproach,
            String secondaryTechnique,
            String dataStructuresUsed,
            String dsaPattern,
            String intuition,
            String stepByStep,
            String whyItWorks,
            String bruteForce,
            Boolean isOptimal,
            String optimizedApproach,
            String timeComplexity,
            String timeComplexityExplanation,
            String spaceComplexity,
            String spaceComplexityExplanation,
            String edgeCases,
            String codeWalkthrough,
            String commonMistakes,
            String revisionSummary,
            String relatedPatterns,
            Integer inputTokens,
            Integer outputTokens,
            Integer totalTokens,
            String errorMessage,
            Instant analyzedAt
    ) {}

    public record RevisionRecordDto(
            UUID id,
            String status,
            String notes,
            Instant revisedAt
    ) {}

    public record ProblemSummaryDto(
            UUID id,
            Integer leetcodeId,
            String title,
            String titleSlug,
            String url,
            String difficulty,
            List<TopicTagDto> topics,
            String detectedApproach,
            String dsaPattern,
            String primaryLanguage,
            String analysisStatus,
            String revisionStatus,
            boolean bookmarked,
            boolean difficult,
            int submissionCount,
            Instant lastSubmittedAt,
            Instant lastRevisedAt,
            Instant nextRevisionAt
    ) {}

    public record RelatedProblemDto(
            UUID id,
            Integer leetcodeId,
            String title,
            String titleSlug,
            String difficulty,
            String detectedApproach,
            String timeComplexity
    ) {}

    public record ProblemDetailDto(
            UUID id,
            Integer leetcodeId,
            String title,
            String titleSlug,
            String url,
            String difficulty,
            UUID primarySubmissionId,
            String revisionStatus,
            boolean bookmarked,
            boolean difficult,
            int revisionCount,
            Instant lastRevisedAt,
            Instant nextRevisionAt,
            List<TopicTagDto> topics,
            List<SubmissionDto> submissions,
            CodeAnalysisDto analysis,
            String personalNotes,
            List<RevisionRecordDto> revisionHistory,
            List<RelatedProblemDto> relatedProblems
    ) {}

    public record UpdateRevisionRequest(
            String revisionStatus,
            Boolean bookmarked,
            Boolean difficult,
            Instant nextRevisionOverride,
            String revisionNotes
    ) {}

    public record UpdateNotesRequest(String content) {}

    public record UpdateTopicsRequest(List<String> topicSlugs) {}

    public record UpdateAnalysisRequest(
            String intuition,
            String detectedApproach,
            String dsaPattern,
            String stepByStep,
            String timeComplexity,
            String spaceComplexity,
            String edgeCases,
            String commonMistakes,
            String revisionSummary
    ) {}

    public record ApproachGroupDto(
            String patternName,
            String slug,
            int problemCount,
            String description,
            String whenToUse,
            String howToRecognize,
            List<ProblemSummaryDto> problems
    ) {}

    public record RevisionCollectionDto(
            UUID id,
            String name,
            String description,
            int problemCount,
            List<UUID> problemIds,
            Instant updatedAt
    ) {}

    public record CreateCollectionRequest(
            String name,
            String description,
            List<UUID> problemIds
    ) {}
}
