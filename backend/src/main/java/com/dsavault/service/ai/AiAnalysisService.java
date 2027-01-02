package com.dsavault.service.ai;

import com.dsavault.domain.entity.*;
import com.dsavault.domain.enums.AnalysisStatus;
import com.dsavault.domain.enums.ImportJobStatus;
import com.dsavault.domain.enums.TopicSource;
import com.dsavault.repository.*;
import com.dsavault.service.ai.AiAnalysisProvider.StructuredAnalysisResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AiAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AiAnalysisService.class);

    private final AiAnalysisProvider aiProvider;
    private final CodeAnalysisRepository codeAnalysisRepository;
    private final SubmissionRepository submissionRepository;
    private final TopicRepository topicRepository;
    private final ProblemTopicRepository problemTopicRepository;
    private final ImportJobRepository importJobRepository;
    private final String defaultModel;
    private final String configuredEnvModel;
    private final Set<UUID> inFlightAnalyses = ConcurrentHashMap.newKeySet();
    private final Set<UUID> cancelledUsers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Set<Thread>> activeThreadsByUser = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public AiAnalysisService(
            AiAnalysisProvider aiProvider,
            CodeAnalysisRepository codeAnalysisRepository,
            SubmissionRepository submissionRepository,
            TopicRepository topicRepository,
            ProblemTopicRepository problemTopicRepository,
            ImportJobRepository importJobRepository,
            @Value("${app.gemini.default-model:gemini-3.5-flash-lite}") String defaultModel,
            @Value("${GEMINI_MODEL:}") String configuredEnvModel) {
        this.aiProvider = aiProvider;
        this.codeAnalysisRepository = codeAnalysisRepository;
        this.submissionRepository = submissionRepository;
        this.topicRepository = topicRepository;
        this.problemTopicRepository = problemTopicRepository;
        this.importJobRepository = importJobRepository;
        this.defaultModel = defaultModel;
        this.configuredEnvModel = configuredEnvModel != null ? configuredEnvModel.trim() : "";
    }

    @Transactional
    public CodeAnalysis enqueueSubmissionAnalysis(Submission submission, boolean forceRegenerate) {
        Optional<CodeAnalysis> existingOpt = codeAnalysisRepository
                .findFirstBySubmissionIdOrderByAnalysisVersionDesc(submission.getId());

        if (existingOpt.isPresent() && !forceRegenerate) {
            CodeAnalysis existing = existingOpt.get();
            if (existing.getStatus() == AnalysisStatus.COMPLETED || existing.getStatus() == AnalysisStatus.PROCESSING) {
                return existing;
            }
        }

        // Cache hit by codeHash scoped to the same user: reuse completed analysis for identical code unless forced
        if (!forceRegenerate && submission.getCodeHash() != null && submission.getUser() != null) {
            List<CodeAnalysis> cachedList = codeAnalysisRepository.findCompletedByCodeHashAndUserId(
                    submission.getCodeHash(), submission.getUser().getId());
            if (!cachedList.isEmpty()) {
                CodeAnalysis cached = cachedList.get(0);
                CodeAnalysis copy = copyFromCached(submission, cached);
                return codeAnalysisRepository.save(copy);
            }
        }

        int nextVersion = existingOpt.map(a -> a.getAnalysisVersion() + 1).orElse(1);
        CodeAnalysis analysis = new CodeAnalysis();
        analysis.setSubmission(submission);
        analysis.setProblem(submission.getProblem());
        analysis.setAnalysisVersion(nextVersion);
        analysis.setStatus(submission.getSourceCode() == null || submission.getSourceCode().isBlank()
                ? AnalysisStatus.NEEDS_REVIEW
                : AnalysisStatus.PENDING);
        if (analysis.getStatus() == AnalysisStatus.NEEDS_REVIEW) {
            analysis.setErrorMessage("Source code not available. Extract via Chrome Extension or file upload.");
        }
        return codeAnalysisRepository.save(analysis);
    }

    public void clearCancellation(UUID userId) {
        if (userId != null) {
            cancelledUsers.remove(userId);
        }
    }

    @Transactional
    public Map<String, Object> stopQueuedAnalyses(UUID userId) {
        cancelledUsers.add(userId);

        Set<Thread> threads = activeThreadsByUser.get(userId);
        if (threads != null) {
            for (Thread t : threads) {
                t.interrupt();
            }
        }

        List<CodeAnalysis> pending = codeAnalysisRepository.findByProblemUserIdAndStatus(userId, AnalysisStatus.PENDING);
        List<CodeAnalysis> processing = codeAnalysisRepository.findByProblemUserIdAndStatus(userId, AnalysisStatus.PROCESSING);
        int stopped = 0;
        for (CodeAnalysis ca : pending) {
            ca.setStatus(AnalysisStatus.FAILED);
            ca.setErrorMessage("Stopped by user");
            codeAnalysisRepository.save(ca);
            stopped++;
        }
        for (CodeAnalysis ca : processing) {
            ca.setStatus(AnalysisStatus.FAILED);
            ca.setErrorMessage("Stopped by user");
            codeAnalysisRepository.save(ca);
            stopped++;
        }

        for (ImportJob job : importJobRepository.findByUserIdOrderByStartedAtDesc(userId)) {
            if ("RUNNING".equalsIgnoreCase(job.getStageFStatus())) {
                job.setStageFStatus("CANCELLED");
                if (job.getStatus() == ImportJobStatus.RUNNING) {
                    job.setStatus(ImportJobStatus.PARTIAL);
                    job.setCompletedAt(Instant.now());
                }
                importJobRepository.save(job);
            }
        }

        return Map.of(
                "stoppedCount", stopped,
                "message", stopped > 0
                        ? "Stopped " + stopped + " queued/running AI analyses."
                        : "AI queue stopped."
        );
    }

    @Async("aiAnalysisExecutor")
    @Transactional
    public void processAnalysisAsync(UUID analysisId, String modelOverride, UUID importJobId) {
        CodeAnalysis analysis = codeAnalysisRepository.findById(analysisId).orElse(null);
        if (analysis == null) return;
        Submission submission = submissionRepository.findByIdWithProblemAndUser(analysis.getSubmission().getId()).orElse(null);
        UUID userId = (submission != null && submission.getUser() != null) ? submission.getUser().getId() : null;
        if (userId != null && cancelledUsers.contains(userId)) {
            if (analysis.getStatus() == AnalysisStatus.PENDING || analysis.getStatus() == AnalysisStatus.PROCESSING) {
                analysis.setStatus(AnalysisStatus.FAILED);
                analysis.setErrorMessage("Stopped by user");
                codeAnalysisRepository.save(analysis);
            }
            return;
        }
        if (analysis.getStatus() == AnalysisStatus.FAILED) {
            return;
        }
        processAnalysisSync(analysisId, modelOverride, importJobId);
    }

    @Transactional
    public CodeAnalysis processAnalysisSync(UUID analysisId, String modelOverride, UUID importJobId) {
        if (!inFlightAnalyses.add(analysisId)) {
            log.info("Skipping overlapping analysis request for {} (already in flight)", analysisId);
            return codeAnalysisRepository.findById(analysisId).orElse(null);
        }
        try {
            return executeAnalysisSync(analysisId, modelOverride, importJobId);
        } finally {
            inFlightAnalyses.remove(analysisId);
        }
    }

    private CodeAnalysis executeAnalysisSync(UUID analysisId, String modelOverride, UUID importJobId) {
        CodeAnalysis analysis = codeAnalysisRepository.findById(analysisId).orElse(null);
        if (analysis == null) return null;

        Submission submission = submissionRepository.findByIdWithProblemAndUser(analysis.getSubmission().getId()).orElse(null);
        if (submission == null || submission.getSourceCode() == null || submission.getSourceCode().isBlank()) {
            analysis.setStatus(AnalysisStatus.NEEDS_REVIEW);
            analysis.setErrorMessage("Missing source code");
            return codeAnalysisRepository.save(analysis);
        }

        UUID userId = submission.getUser() != null ? submission.getUser().getId() : null;
        if (userId != null && cancelledUsers.contains(userId)) {
            analysis.setStatus(AnalysisStatus.FAILED);
            analysis.setErrorMessage("Stopped by user");
            return codeAnalysisRepository.save(analysis);
        }

        String model = (modelOverride != null && !modelOverride.isBlank())
                ? modelOverride.trim()
                : (!configuredEnvModel.isEmpty() ? configuredEnvModel : defaultModel);
        analysis.setStatus(AnalysisStatus.PROCESSING);
        analysis.setAiModel(model);
        codeAnalysisRepository.save(analysis);

        Thread currentThread = Thread.currentThread();
        if (userId != null) {
            activeThreadsByUser.computeIfAbsent(userId, k -> ConcurrentHashMap.newKeySet()).add(currentThread);
        }
        try {
            StructuredAnalysisResult result = aiProvider.analyze(submission.getProblem(), submission, model);
            applyResult(analysis, result);
            analysis.setStatus(result.incompleteOrAmbiguous() ? AnalysisStatus.NEEDS_REVIEW : AnalysisStatus.COMPLETED);
            analysis.setAnalyzedAt(Instant.now());
            analysis.setErrorMessage(result.incompleteOrAmbiguous() ? "Code flagged as incomplete or ambiguous" : null);
            CodeAnalysis saved = codeAnalysisRepository.save(analysis);

            attachSuggestedTopics(submission.getProblem(), result.suggestedTopics());
            updateImportJobCounters(importJobId, true);
            return saved;
        } catch (Exception e) {
            log.warn("AI analysis failed for analysis {}: {}", analysisId, e.getMessage());
            analysis.setStatus(AnalysisStatus.FAILED);
            analysis.setErrorMessage(e.getMessage());
            CodeAnalysis saved = codeAnalysisRepository.save(analysis);
            updateImportJobCounters(importJobId, false);
            return saved;
        } finally {
            if (userId != null) {
                Set<Thread> set = activeThreadsByUser.get(userId);
                if (set != null) {
                    set.remove(currentThread);
                }
            }
        }
    }

    private void applyResult(CodeAnalysis a, StructuredAnalysisResult r) {
        a.setProblemUnderstanding(r.problemUnderstanding());
        a.setDetectedApproach(r.detectedApproach());
        a.setSecondaryTechnique(r.secondaryTechnique());
        a.setDataStructuresUsed(r.dataStructuresUsed());
        a.setDsaPattern(r.dsaPattern());
        a.setIntuition(r.intuition());
        a.setStepByStep(r.stepByStep());
        a.setWhyItWorks(r.whyItWorks());
        a.setBruteForce(r.bruteForce());
        a.setIsOptimal(r.isOptimal());
        a.setOptimizedApproach(r.optimizedApproach());
        a.setTimeComplexity(r.timeComplexity());
        a.setTimeComplexityExplanation(r.timeComplexityExplanation());
        a.setSpaceComplexity(r.spaceComplexity());
        a.setSpaceComplexityExplanation(r.spaceComplexityExplanation());
        a.setEdgeCases(r.edgeCases());
        a.setCodeWalkthrough(r.codeWalkthrough());
        a.setCommonMistakes(r.commonMistakes());
        a.setRevisionSummary(r.revisionSummary());
        a.setRelatedPatterns(r.relatedPatterns());
        a.setInputTokens(r.inputTokens());
        a.setOutputTokens(r.outputTokens());
        a.setTotalTokens(r.totalTokens());
    }

    private void attachSuggestedTopics(Problem problem, List<String> topicNames) {
        if (topicNames != null) {
            for (String name : topicNames) {
                com.dsavault.service.TopicNormalizer.toCanonicalSlug(name)
                        .flatMap(topicRepository::findBySlug)
                        .or(() -> topicRepository.findByNameIgnoreCase(name.trim()))
                        .ifPresent(topic -> {
                            ProblemTopicId id = new ProblemTopicId(problem.getId(), topic.getId());
                            if (!problemTopicRepository.existsById(id)) {
                                problemTopicRepository.save(new ProblemTopic(problem, topic, TopicSource.AI));
                            }
                        });
            }
        }
        submissionRepository.findByProblemIdOrderBySubmittedAtDesc(problem.getId()).stream()
                .findFirst()
                .ifPresent(sub -> {
                    for (String slug : com.dsavault.service.TopicNormalizer.detectSlugsFromCodeAndTitle(problem.getTitle(), sub.getSourceCode())) {
                        topicRepository.findBySlug(slug).ifPresent(topic -> {
                            ProblemTopicId id = new ProblemTopicId(problem.getId(), topic.getId());
                            if (!problemTopicRepository.existsById(id)) {
                                problemTopicRepository.save(new ProblemTopic(problem, topic, TopicSource.AI));
                            }
                        });
                    }
                });
    }

    private CodeAnalysis copyFromCached(Submission submission, CodeAnalysis cached) {
        CodeAnalysis copy = new CodeAnalysis();
        copy.setSubmission(submission);
        copy.setProblem(submission.getProblem());
        copy.setStatus(AnalysisStatus.COMPLETED);
        copy.setAiModel(cached.getAiModel());
        copy.setAnalysisVersion(cached.getAnalysisVersion());
        copy.setProblemUnderstanding(cached.getProblemUnderstanding());
        copy.setDetectedApproach(cached.getDetectedApproach());
        copy.setSecondaryTechnique(cached.getSecondaryTechnique());
        copy.setDataStructuresUsed(cached.getDataStructuresUsed());
        copy.setDsaPattern(cached.getDsaPattern());
        copy.setIntuition(cached.getIntuition());
        copy.setStepByStep(cached.getStepByStep());
        copy.setWhyItWorks(cached.getWhyItWorks());
        copy.setBruteForce(cached.getBruteForce());
        copy.setIsOptimal(cached.getIsOptimal());
        copy.setOptimizedApproach(cached.getOptimizedApproach());
        copy.setTimeComplexity(cached.getTimeComplexity());
        copy.setTimeComplexityExplanation(cached.getTimeComplexityExplanation());
        copy.setSpaceComplexity(cached.getSpaceComplexity());
        copy.setSpaceComplexityExplanation(cached.getSpaceComplexityExplanation());
        copy.setEdgeCases(cached.getEdgeCases());
        copy.setCodeWalkthrough(cached.getCodeWalkthrough());
        copy.setCommonMistakes(cached.getCommonMistakes());
        copy.setRevisionSummary(cached.getRevisionSummary());
        copy.setRelatedPatterns(cached.getRelatedPatterns());
        copy.setInputTokens(0);
        copy.setOutputTokens(0);
        copy.setTotalTokens(0);
        copy.setAnalyzedAt(Instant.now());
        return copy;
    }

    private void updateImportJobCounters(UUID importJobId, boolean success) {
        if (importJobId == null) return;
        importJobRepository.findById(importJobId).ifPresent(job -> {
            if (success) {
                job.setAnalysesCompleted(job.getAnalysesCompleted() + 1);
            } else {
                job.setAnalysesFailed(job.getAnalysesFailed() + 1);
            }
            importJobRepository.save(job);
        });
    }
}
