package com.dsavault.domain.entity;

import com.dsavault.domain.enums.AnalysisStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "code_analyses")
public class CodeAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AnalysisStatus status = AnalysisStatus.PENDING;

    @Column(name = "ai_model", length = 80)
    private String aiModel;

    @Column(name = "analysis_version", nullable = false)
    private int analysisVersion = 1;

    @Column(name = "problem_understanding", columnDefinition = "TEXT")
    private String problemUnderstanding;

    @Column(name = "detected_approach", length = 150)
    private String detectedApproach;

    @Column(name = "secondary_technique", length = 150)
    private String secondaryTechnique;

    @Column(name = "data_structures_used", columnDefinition = "TEXT")
    private String dataStructuresUsed;

    @Column(name = "dsa_pattern", length = 150)
    private String dsaPattern;

    @Column(columnDefinition = "TEXT")
    private String intuition;

    @Column(name = "step_by_step", columnDefinition = "TEXT")
    private String stepByStep;

    @Column(name = "why_it_works", columnDefinition = "TEXT")
    private String whyItWorks;

    @Column(name = "brute_force", columnDefinition = "TEXT")
    private String bruteForce;

    @Column(name = "optimized_approach", columnDefinition = "TEXT")
    private String optimizedApproach;

    @Column(name = "is_optimal")
    private Boolean isOptimal;

    @Column(name = "time_complexity", length = 120)
    private String timeComplexity;

    @Column(name = "time_complexity_explanation", columnDefinition = "TEXT")
    private String timeComplexityExplanation;

    @Column(name = "space_complexity", length = 120)
    private String spaceComplexity;

    @Column(name = "space_complexity_explanation", columnDefinition = "TEXT")
    private String spaceComplexityExplanation;

    @Column(name = "edge_cases", columnDefinition = "TEXT")
    private String edgeCases;

    @Column(name = "code_walkthrough", columnDefinition = "TEXT")
    private String codeWalkthrough;

    @Column(name = "common_mistakes", columnDefinition = "TEXT")
    private String commonMistakes;

    @Column(name = "revision_summary", columnDefinition = "TEXT")
    private String revisionSummary;

    @Column(name = "related_patterns", columnDefinition = "TEXT")
    private String relatedPatterns;

    @Column(name = "input_tokens")
    private Integer inputTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    @Column(name = "total_tokens")
    private Integer totalTokens;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "analyzed_at")
    private Instant analyzedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Submission getSubmission() { return submission; }
    public void setSubmission(Submission submission) { this.submission = submission; }
    public Problem getProblem() { return problem; }
    public void setProblem(Problem problem) { this.problem = problem; }
    public AnalysisStatus getStatus() { return status; }
    public void setStatus(AnalysisStatus status) { this.status = status; }
    public String getAiModel() { return aiModel; }
    public void setAiModel(String aiModel) { this.aiModel = aiModel; }
    public int getAnalysisVersion() { return analysisVersion; }
    public void setAnalysisVersion(int analysisVersion) { this.analysisVersion = analysisVersion; }
    public String getProblemUnderstanding() { return problemUnderstanding; }
    public void setProblemUnderstanding(String problemUnderstanding) { this.problemUnderstanding = problemUnderstanding; }
    public String getDetectedApproach() { return detectedApproach; }
    public void setDetectedApproach(String detectedApproach) { this.detectedApproach = detectedApproach; }
    public String getSecondaryTechnique() { return secondaryTechnique; }
    public void setSecondaryTechnique(String secondaryTechnique) { this.secondaryTechnique = secondaryTechnique; }
    public String getDataStructuresUsed() { return dataStructuresUsed; }
    public void setDataStructuresUsed(String dataStructuresUsed) { this.dataStructuresUsed = dataStructuresUsed; }
    public String getDsaPattern() { return dsaPattern; }
    public void setDsaPattern(String dsaPattern) { this.dsaPattern = dsaPattern; }
    public String getIntuition() { return intuition; }
    public void setIntuition(String intuition) { this.intuition = intuition; }
    public String getStepByStep() { return stepByStep; }
    public void setStepByStep(String stepByStep) { this.stepByStep = stepByStep; }
    public String getWhyItWorks() { return whyItWorks; }
    public void setWhyItWorks(String whyItWorks) { this.whyItWorks = whyItWorks; }
    public String getBruteForce() { return bruteForce; }
    public void setBruteForce(String bruteForce) { this.bruteForce = bruteForce; }
    public String getOptimizedApproach() { return optimizedApproach; }
    public void setOptimizedApproach(String optimizedApproach) { this.optimizedApproach = optimizedApproach; }
    public Boolean getIsOptimal() { return isOptimal; }
    public void setIsOptimal(Boolean isOptimal) { this.isOptimal = isOptimal; }
    public String getTimeComplexity() { return timeComplexity; }
    public void setTimeComplexity(String timeComplexity) { this.timeComplexity = timeComplexity; }
    public String getTimeComplexityExplanation() { return timeComplexityExplanation; }
    public void setTimeComplexityExplanation(String timeComplexityExplanation) { this.timeComplexityExplanation = timeComplexityExplanation; }
    public String getSpaceComplexity() { return spaceComplexity; }
    public void setSpaceComplexity(String spaceComplexity) { this.spaceComplexity = spaceComplexity; }
    public String getSpaceComplexityExplanation() { return spaceComplexityExplanation; }
    public void setSpaceComplexityExplanation(String spaceComplexityExplanation) { this.spaceComplexityExplanation = spaceComplexityExplanation; }
    public String getEdgeCases() { return edgeCases; }
    public void setEdgeCases(String edgeCases) { this.edgeCases = edgeCases; }
    public String getCodeWalkthrough() { return codeWalkthrough; }
    public void setCodeWalkthrough(String codeWalkthrough) { this.codeWalkthrough = codeWalkthrough; }
    public String getCommonMistakes() { return commonMistakes; }
    public void setCommonMistakes(String commonMistakes) { this.commonMistakes = commonMistakes; }
    public String getRevisionSummary() { return revisionSummary; }
    public void setRevisionSummary(String revisionSummary) { this.revisionSummary = revisionSummary; }
    public String getRelatedPatterns() { return relatedPatterns; }
    public void setRelatedPatterns(String relatedPatterns) { this.relatedPatterns = relatedPatterns; }
    public Integer getInputTokens() { return inputTokens; }
    public void setInputTokens(Integer inputTokens) { this.inputTokens = inputTokens; }
    public Integer getOutputTokens() { return outputTokens; }
    public void setOutputTokens(Integer outputTokens) { this.outputTokens = outputTokens; }
    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getAnalyzedAt() { return analyzedAt; }
    public void setAnalyzedAt(Instant analyzedAt) { this.analyzedAt = analyzedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
