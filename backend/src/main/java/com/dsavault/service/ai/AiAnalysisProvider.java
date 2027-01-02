package com.dsavault.service.ai;

import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.entity.Submission;
import java.util.List;

public interface AiAnalysisProvider {

    StructuredAnalysisResult analyze(Problem problem, Submission submission, String model);

    record StructuredAnalysisResult(
            boolean incompleteOrAmbiguous,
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
            List<String> suggestedTopics,
            Integer inputTokens,
            Integer outputTokens,
            Integer totalTokens
    ) {}
}
