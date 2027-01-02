package com.dsavault.service;

import com.dsavault.domain.entity.*;
import com.dsavault.domain.enums.*;
import com.dsavault.dto.ImportDto.*;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.*;
import com.dsavault.security.JwtService;
import com.dsavault.service.ai.AiAnalysisService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.*;

@Service
public class ImportService {

    private final LeetCodeClient leetCodeClient;
    private final FileImportParser fileImportParser;
    private final LeetCodeProfileRepository profileRepository;
    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final TopicRepository topicRepository;
    private final ProblemTopicRepository problemTopicRepository;
    private final ImportJobRepository importJobRepository;
    private final ImportJobItemRepository importJobItemRepository;
    private final CodeAnalysisRepository codeAnalysisRepository;
    private final AiAnalysisService aiAnalysisService;

    public ImportService(
            LeetCodeClient leetCodeClient,
            FileImportParser fileImportParser,
            LeetCodeProfileRepository profileRepository,
            ProblemRepository problemRepository,
            SubmissionRepository submissionRepository,
            TopicRepository topicRepository,
            ProblemTopicRepository problemTopicRepository,
            ImportJobRepository importJobRepository,
            ImportJobItemRepository importJobItemRepository,
            CodeAnalysisRepository codeAnalysisRepository,
            AiAnalysisService aiAnalysisService) {
        this.leetCodeClient = leetCodeClient;
        this.fileImportParser = fileImportParser;
        this.profileRepository = profileRepository;
        this.problemRepository = problemRepository;
        this.submissionRepository = submissionRepository;
        this.topicRepository = topicRepository;
        this.problemTopicRepository = problemTopicRepository;
        this.importJobRepository = importJobRepository;
        this.importJobItemRepository = importJobItemRepository;
        this.codeAnalysisRepository = codeAnalysisRepository;
        this.aiAnalysisService = aiAnalysisService;
    }

    @Transactional
    public ImportJobResponse startProfileImport(User user, ProfileImportRequest request) {
        String username = leetCodeClient.extractUsername(request.usernameOrUrl());
        PublicProfileInfo info = leetCodeClient.fetchPublicProfile(username);

        LeetCodeProfile profile = profileRepository
                .findByUserIdAndUsernameIgnoreCase(user.getId(), info.username())
                .orElseGet(LeetCodeProfile::new);
        profile.setUser(user);
        profile.setUsername(info.username());
        profile.setProfileUrl(info.profileUrl());
        profile.setTotalSolved(info.totalSolved());
        profile.setEasySolved(info.easySolved());
        profile.setMediumSolved(info.mediumSolved());
        profile.setHardSolved(info.hardSolved());
        profile.setLastSyncedAt(Instant.now());
        profileRepository.save(profile);

        ImportJob job = new ImportJob();
        job.setUser(user);
        job.setLeetcodeUsername(info.username());
        job.setSourceType(ImportSourceType.PUBLIC_PROFILE);
        job.setStatus(ImportJobStatus.PARTIAL);
        job.setProfileVerified(true);
        job.setProfileTotalSolved(info.totalSolved());
        job.setStageAStatus("COMPLETED");
        job.setStageBStatus("INCOMPLETE");
        job.setStageCStatus("PENDING_EXTENSION");
        job.setStageDStatus("PENDING_EXTENSION");
        job.setStageEStatus("COMPLETED");
        job.setStageFStatus("PENDING");
        job = importJobRepository.save(job);

        ingestSubmissionsIntoJob(user, job, info.recentSubmissions(), true);

        long totalImportedInDb = problemRepository.countByUserId(user.getId());
        job.setProblemsImported((int) totalImportedInDb);
        if (info.totalSolved() > 0 && totalImportedInDb >= info.totalSolved()) {
            job.setStageBStatus("COMPLETED");
        } else {
            job.setStageBStatus("INCOMPLETE");
        }
        job.setCompletedAt(Instant.now());
        job = importJobRepository.save(job);

        String msg = String.format(
                "Stage A complete: Profile @%s verified (%d total solved, %d accepted submissions). " +
                "Public API only exposes %d recent accepted problems without source code. " +
                "Run the Chrome Extension to complete Stage B (all %d solved problems), Stage C (historical submissions), and Stage D (Java source code).",
                info.username(), info.totalSolved(), info.totalAcceptedSubmissionsCount(),
                job.getProblemsDiscovered(), info.totalSolved()
        );
        return toResponse(job, true, msg);
    }

    @Transactional
    public ImportJobResponse ingestExtensionProblems(User user, ExtensionProblemsRequest request) {
        ImportJob job = resolveOrCreateExtensionJob(user, request.importJobId(), request.username(), request.profileTotalSolved());
        job.setStageAStatus("COMPLETED");
        job.setStageBStatus("RUNNING");

        Set<UUID> touched = new HashSet<>();
        for (DiscoveredProblemDto dto : request.problems()) {
            Problem problem = problemRepository.findByUserIdAndTitleSlug(user.getId(), dto.titleSlug())
                    .orElseGet(Problem::new);
            problem.setUser(user);
            if (dto.leetcodeId() != null) problem.setLeetcodeId(dto.leetcodeId());
            problem.setTitle(dto.title());
            problem.setTitleSlug(dto.titleSlug());
            problem.setUrl(dto.url() != null ? dto.url() : "https://leetcode.com/problems/" + dto.titleSlug() + "/");
            if (dto.difficulty() != null && !"UNKNOWN".equalsIgnoreCase(dto.difficulty())) {
                problem.setDifficulty(Difficulty.fromString(dto.difficulty()));
            }
            final Problem saved = problemRepository.save(problem);
            touched.add(saved.getId());
            attachTopicTags(saved, dto.topicTags());
        }

        long totalInDb = problemRepository.countByUserId(user.getId());
        job.setProblemsDiscovered(Math.max(job.getProblemsDiscovered(), (int) totalInDb));
        job.setProblemsImported((int) totalInDb);
        if (job.getProfileTotalSolved() == 0 || totalInDb >= job.getProfileTotalSolved()) {
            job.setStageBStatus("COMPLETED");
        } else {
            job.setStageBStatus("INCOMPLETE");
        }
        job.setStageEStatus("COMPLETED");
        job = importJobRepository.save(job);
        return toResponse(job, false, "Stage B: Discovered and persisted " + totalInDb + " solved problems.");
    }

    @Transactional
    public ImportJobResponse ingestExtensionBatch(User user, ExtensionBatchRequest request) {
        ImportJob job = resolveOrCreateExtensionJob(user, request.importJobId(), request.username(), null);
        job.setStageAStatus("COMPLETED");
        job.setStageCStatus("RUNNING");
        job.setStageDStatus("RUNNING");

        List<ExtractedSubmissionDto> incoming = request.submissions() != null ? request.submissions() : List.of();
        List<CodeAnalysis> toAnalyze = incoming.isEmpty()
                ? List.of()
                : ingestSubmissionsIntoJob(user, job, incoming, true); // Save code only; do not auto-run Gemini

        if (request.totalSubmissionsDiscovered() != null) {
            job.setSubmissionsDiscovered(Math.max(job.getSubmissionsDiscovered(), request.totalSubmissionsDiscovered()));
        }
        if (request.totalAcceptedSubmissions() != null) {
            job.setAcceptedSubmissions(Math.max(job.getAcceptedSubmissions(), request.totalAcceptedSubmissions()));
        }
        if (request.totalJavaSubmissions() != null) {
            job.setJavaSubmissions(Math.max(job.getJavaSubmissions(), request.totalJavaSubmissions()));
        }
        long totalInDb = problemRepository.countByUserId(user.getId());
        job.setProblemsImported((int) totalInDb);
        job.setProblemsDiscovered(Math.max(job.getProblemsDiscovered(), (int) totalInDb));
        if (job.getProfileTotalSolved() > 0 && totalInDb >= job.getProfileTotalSolved()) {
            job.setStageBStatus("COMPLETED");
        }

        int skippedExisting = request.skippedExistingCount() != null ? request.skippedExistingCount() : 0;
        boolean hasAnySubmissions = job.getSubmissionsDiscovered() > 0;
        boolean hasAnyCodes = job.getCodesExtracted() > 0 || skippedExisting > 0;

        if (request.finalBatch()) {
            job.setStageCStatus(hasAnySubmissions ? "COMPLETED" : "FAILED");
            job.setStageDStatus(hasAnyCodes ? "COMPLETED" : "FAILED");
            job.setStageEStatus("COMPLETED");
            job.setStageFStatus(toAnalyze.isEmpty() ? "NOT_STARTED" : "PENDING");
            job.setStatus(hasAnySubmissions ? ImportJobStatus.COMPLETED : ImportJobStatus.FAILED);
            job.setCompletedAt(Instant.now());
        } else {
            job.setStageEStatus("COMPLETED");
            job.setStatus(ImportJobStatus.RUNNING);
        }
        job = importJobRepository.save(job);

        String msg = incoming.isEmpty() && skippedExisting > 0
                ? String.format("All %d accepted submissions already have valid source code in the local database (0 duplicates created).", skippedExisting)
                : String.format("Batch saved: %d new/updated codes persisted, %d already cached.", job.getCodesExtracted(), skippedExisting);
        return toResponse(job, false, msg);
    }

    @Transactional
    public ImportJobResponse importFromFile(User user, MultipartFile file) {
        List<ExtractedSubmissionDto> items = fileImportParser.parse(file);
        ImportJob job = new ImportJob();
        job.setUser(user);
        job.setSourceType(ImportSourceType.FILE_UPLOAD);
        job.setStatus(ImportJobStatus.RUNNING);
        job.setProfileVerified(true);
        job.setStageAStatus("COMPLETED");
        job.setStageBStatus("COMPLETED");
        job.setStageCStatus("COMPLETED");
        job.setStageDStatus("COMPLETED");
        job.setStageEStatus("RUNNING");
        job = importJobRepository.save(job);

        List<CodeAnalysis> toAnalyze = ingestSubmissionsIntoJob(user, job, items, false);
        job.setProblemsImported((int) problemRepository.countByUserId(user.getId()));
        job.setStageEStatus("COMPLETED");
        job.setStageFStatus(toAnalyze.isEmpty() ? "COMPLETED" : "RUNNING");
        job.setStatus(ImportJobStatus.COMPLETED);
        job.setCompletedAt(Instant.now());
        job = importJobRepository.save(job);

        for (CodeAnalysis analysis : toAnalyze) {
            aiAnalysisService.processAnalysisAsync(analysis.getId(), user.getPreferredAiModel(), job.getId());
        }

        return toResponse(job, false, "File imported (" + items.size() + " submissions processed).");
    }

    @Transactional
    public LatestSubmissionResult importLatestSubmission(User user, LatestSubmissionRequest request) {
        ExtractedSubmissionDto dto = request.submission();
        Optional<Submission> existingSub = submissionRepository
                .findByUserIdAndLeetcodeSubmissionId(user.getId(), dto.leetcodeSubmissionId());

        if (existingSub.isPresent()) {
            Submission sub = existingSub.get();
            Problem prob = sub.getProblem();
            String analysisStatus = codeAnalysisRepository
                    .findFirstBySubmissionIdOrderByAnalysisVersionDesc(sub.getId())
                    .map(a -> a.getStatus().name())
                    .orElse("NOT_ANALYZED");
            return new LatestSubmissionResult(
                    "ALREADY_SYNCHRONIZED",
                    true,
                    prob.getId(),
                    sub.getId(),
                    sub.getLeetcodeSubmissionId(),
                    prob.getLeetcodeId(),
                    prob.getTitle(),
                    prob.getTitleSlug(),
                    sub.getLanguage(),
                    sub.getSourceCode() != null && !sub.getSourceCode().isBlank(),
                    analysisStatus,
                    sub.getCreatedAt(),
                    "Already synchronized"
            );
        }

        Problem problem = problemRepository.findByUserIdAndTitleSlug(user.getId(), dto.titleSlug())
                .orElseGet(Problem::new);
        boolean isNewProblem = (problem.getId() == null);
        problem.setUser(user);
        if (dto.leetcodeId() != null) problem.setLeetcodeId(dto.leetcodeId());
        if (isNewProblem || problem.getTitle() == null) problem.setTitle(dto.title());
        problem.setTitleSlug(dto.titleSlug());
        problem.setUrl(dto.url() != null ? dto.url() : "https://leetcode.com/problems/" + dto.titleSlug() + "/");
        if (dto.difficulty() != null && !"UNKNOWN".equalsIgnoreCase(dto.difficulty())) {
            problem.setDifficulty(Difficulty.fromString(dto.difficulty()));
        } else if (isNewProblem) {
            problem.setDifficulty(Difficulty.UNKNOWN);
        }
        final Problem savedProblem = problemRepository.save(problem);
        attachTopicTags(savedProblem, dto.topicTags());

        Submission sub = new Submission();
        sub.setProblem(savedProblem);
        sub.setUser(user);
        sub.setLeetcodeSubmissionId(dto.leetcodeSubmissionId());
        sub.setLanguage(dto.language() != null ? dto.language().toLowerCase() : "java");
        sub.setStatus(dto.status() != null ? dto.status() : "Accepted");
        sub.setRuntime(dto.runtime());
        sub.setMemory(dto.memory());
        if (dto.submittedAtEpochSeconds() != null) {
            sub.setSubmittedAt(Instant.ofEpochSecond(dto.submittedAtEpochSeconds()));
        }
        boolean hasCode = dto.sourceCode() != null && !dto.sourceCode().isBlank();
        if (hasCode) {
            sub.setSourceCode(dto.sourceCode());
            sub.setCodeHash(JwtService.sha256Hex(dto.sourceCode()));
        }
        sub = submissionRepository.save(sub);
        updatePrimarySubmissionIfAppropriate(savedProblem, sub);

        String analysisStatus = "NOT_ANALYZED";
        if (request.analyzeWithAi() && hasCode) {
            CodeAnalysis analysis = aiAnalysisService.enqueueSubmissionAnalysis(sub, false);
            if (analysis.getStatus() == AnalysisStatus.PENDING) {
                aiAnalysisService.processAnalysisAsync(analysis.getId(), user.getPreferredAiModel(), null);
                analysisStatus = "PROCESSING";
            } else {
                analysisStatus = analysis.getStatus().name();
            }
        }

        return new LatestSubmissionResult(
                "IMPORTED",
                false,
                savedProblem.getId(),
                sub.getId(),
                sub.getLeetcodeSubmissionId(),
                savedProblem.getLeetcodeId(),
                savedProblem.getTitle(),
                savedProblem.getTitleSlug(),
                sub.getLanguage(),
                hasCode,
                analysisStatus,
                sub.getCreatedAt(),
                "Imported latest " + sub.getLanguage().toUpperCase() + " submission (code saved without AI call)."
        );
    }

    public LatestSubmissionResult getLatestSynchronizedStatus(User user) {
        return submissionRepository.findByUserId(user.getId()).stream()
                .max(Comparator.comparing(Submission::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(sub -> {
                    Problem p = sub.getProblem();
                    String analysisStatus = codeAnalysisRepository
                            .findFirstBySubmissionIdOrderByAnalysisVersionDesc(sub.getId())
                            .map(a -> a.getStatus().name())
                            .orElse("NOT_ANALYZED");
                    return new LatestSubmissionResult(
                            "SYNCHRONIZED",
                            false,
                            p.getId(),
                            sub.getId(),
                            sub.getLeetcodeSubmissionId(),
                            p.getLeetcodeId(),
                            p.getTitle(),
                            p.getTitleSlug(),
                            sub.getLanguage(),
                            sub.getSourceCode() != null && !sub.getSourceCode().isBlank(),
                            analysisStatus,
                            sub.getCreatedAt(),
                            "Last synchronized submission"
                    );
                })
                .orElse(null);
    }

    @Transactional
    public ImportJobResponse retryFailedAnalyses(User user, UUID jobId) {
        ImportJob job = importJobRepository.findByIdAndUserId(jobId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Import job not found"));

        aiAnalysisService.clearCancellation(user.getId());
        List<CodeAnalysis> toRetry = findRetryableAnalyses(user.getId());

        job.setAnalysesFailed(0);
        job.setStageFStatus(toRetry.isEmpty() ? "COMPLETED" : "RUNNING");
        importJobRepository.save(job);

        enqueueAnalysesForRetry(toRetry, user.getPreferredAiModel(), job.getId());
        return toResponse(job, false, "Queued " + toRetry.size() + " pending/failed analyses for Gemini processing.");
    }

    @Transactional
    public Map<String, Object> retryAllPendingAnalyses(User user) {
        aiAnalysisService.clearCancellation(user.getId());
        List<CodeAnalysis> toRetry = findRetryableAnalyses(user.getId());
        enqueueAnalysesForRetry(toRetry, user.getPreferredAiModel(), null);
        String msg = toRetry.isEmpty()
                ? "No pending or failed AI analyses found."
                : "Queued " + toRetry.size() + " pending/failed analyses for Gemini processing.";
        return Map.of("queuedCount", toRetry.size(), "message", msg);
    }

    @Transactional
    public Map<String, Object> stopAiAnalyses(User user) {
        return aiAnalysisService.stopQueuedAnalyses(user.getId());
    }

    private List<CodeAnalysis> findRetryableAnalyses(UUID userId) {
        List<CodeAnalysis> toRetry = new ArrayList<>();
        toRetry.addAll(codeAnalysisRepository.findLatestByProblemUserIdAndStatus(userId, AnalysisStatus.FAILED));
        toRetry.addAll(codeAnalysisRepository.findLatestByProblemUserIdAndStatus(userId, AnalysisStatus.PENDING));
        return toRetry;
    }

    private void enqueueAnalysesForRetry(List<CodeAnalysis> toRetry, String model, UUID jobId) {
        for (CodeAnalysis analysis : toRetry) {
            aiAnalysisService.processAnalysisAsync(analysis.getId(), model, jobId);
        }
    }

    public List<String> getExistingExtractedSubmissionIds(User user) {
        return submissionRepository.findByUserId(user.getId()).stream()
                .filter(s -> s.getSourceCode() != null && !s.getSourceCode().isBlank())
                .map(Submission::getLeetcodeSubmissionId)
                .toList();
    }

    public List<ImportJobResponse> getImportHistory(User user) {
        return importJobRepository.findByUserIdOrderByStartedAtDesc(user.getId()).stream()
                .map(j -> toResponse(j, j.getSourceType() == ImportSourceType.PUBLIC_PROFILE && !"COMPLETED".equals(j.getStageDStatus()), null))
                .toList();
    }

    public ImportJobResponse getImportJob(User user, UUID jobId) {
        ImportJob job = importJobRepository.findByIdAndUserId(jobId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Import job not found"));
        return toResponse(job, jNeedsExtension(job), null);
    }

    private boolean jNeedsExtension(ImportJob job) {
        return !"COMPLETED".equals(job.getStageDStatus());
    }

    private ImportJob resolveOrCreateExtensionJob(User user, UUID importJobId, String username, Integer profileTotalSolved) {
        if (importJobId != null) {
            ImportJob existing = importJobRepository.findByIdAndUserId(importJobId, user.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Import job not found"));
            if (profileTotalSolved != null && profileTotalSolved > 0) {
                existing.setProfileTotalSolved(profileTotalSolved);
            }
            if (username != null && !username.isBlank()) {
                existing.setLeetcodeUsername(username);
            }
            return existing;
        }
        ImportJob job = new ImportJob();
        job.setUser(user);
        job.setLeetcodeUsername(username);
        job.setSourceType(ImportSourceType.CHROME_EXTENSION);
        job.setStatus(ImportJobStatus.RUNNING);
        job.setProfileVerified(true);
        if (profileTotalSolved != null && profileTotalSolved > 0) {
            job.setProfileTotalSolved(profileTotalSolved);
        } else {
            profileRepository.findByUserIdOrderByUpdatedAtDesc(user.getId()).stream().findFirst()
                    .ifPresent(p -> job.setProfileTotalSolved(p.getTotalSolved()));
        }
        return importJobRepository.save(job);
    }

    private List<CodeAnalysis> ingestSubmissionsIntoJob(
            User user,
            ImportJob job,
            List<ExtractedSubmissionDto> items,
            boolean skipAsyncAnalysis) {

        Set<UUID> touchedProblems = new HashSet<>();
        List<CodeAnalysis> queuedAnalyses = new ArrayList<>();
        int subsProcessed = 0;
        int acceptedCount = 0;
        int javaCount = 0;
        int codesExtracted = 0;

        for (ExtractedSubmissionDto dto : items) {
            Problem problem = problemRepository.findByUserIdAndTitleSlug(user.getId(), dto.titleSlug())
                    .orElseGet(Problem::new);
            boolean isNewProblem = (problem.getId() == null);
            problem.setUser(user);
            if (dto.leetcodeId() != null) problem.setLeetcodeId(dto.leetcodeId());
            problem.setTitle(dto.title());
            problem.setTitleSlug(dto.titleSlug());
            problem.setUrl(dto.url() != null ? dto.url() : "https://leetcode.com/problems/" + dto.titleSlug() + "/");
            if (dto.difficulty() != null && !"UNKNOWN".equalsIgnoreCase(dto.difficulty())) {
                problem.setDifficulty(Difficulty.fromString(dto.difficulty()));
            } else if (isNewProblem) {
                problem.setDifficulty(Difficulty.UNKNOWN);
            }
            final Problem savedProblem = problemRepository.save(problem);
            touchedProblems.add(savedProblem.getId());
            attachTopicTags(savedProblem, dto.topicTags());

            Optional<Submission> existingSub = submissionRepository
                    .findByUserIdAndLeetcodeSubmissionId(user.getId(), dto.leetcodeSubmissionId());

            Submission sub = existingSub.orElseGet(Submission::new);
            boolean alreadyHasValidCode = existingSub.isPresent()
                    && sub.getSourceCode() != null && !sub.getSourceCode().isBlank();

            sub.setProblem(savedProblem);
            sub.setUser(user);
            sub.setLeetcodeSubmissionId(dto.leetcodeSubmissionId());
            if (dto.language() != null && !alreadyHasValidCode) sub.setLanguage(dto.language().toLowerCase());
            if (dto.status() != null) sub.setStatus(dto.status());
            if (dto.runtime() != null && sub.getRuntime() == null) sub.setRuntime(dto.runtime());
            if (dto.memory() != null && sub.getMemory() == null) sub.setMemory(dto.memory());
            if (dto.submittedAtEpochSeconds() != null && sub.getSubmittedAt() == null) {
                sub.setSubmittedAt(Instant.ofEpochSecond(dto.submittedAtEpochSeconds()));
            }

            boolean hasCode = dto.sourceCode() != null && !dto.sourceCode().isBlank();
            boolean recoveredOrNewCode = hasCode && !alreadyHasValidCode;
            if (recoveredOrNewCode) {
                // Preserve original code without modification; never overwrite existing valid code
                sub.setSourceCode(dto.sourceCode());
                sub.setCodeHash(JwtService.sha256Hex(dto.sourceCode()));
                codesExtracted++;
            }
            sub = submissionRepository.save(sub);
            subsProcessed++;
            if ("Accepted".equalsIgnoreCase(sub.getStatus())) acceptedCount++;
            if ("java".equalsIgnoreCase(sub.getLanguage())) javaCount++;

            updatePrimarySubmissionIfAppropriate(savedProblem, sub);

            ImportJobItem jobItem = new ImportJobItem();
            jobItem.setImportJob(job);
            jobItem.setProblemSlug(dto.titleSlug());
            jobItem.setLeetcodeSubmissionId(dto.leetcodeSubmissionId());
            jobItem.setStatus(hasCode ? "EXTRACTED" : "NO_SOURCE_CODE");
            importJobItemRepository.save(jobItem);

            CodeAnalysis analysis = aiAnalysisService.enqueueSubmissionAnalysis(sub, false);
            if (!skipAsyncAnalysis && analysis.getStatus() == AnalysisStatus.PENDING) {
                queuedAnalyses.add(analysis);
            }
        }

        job.setProblemsDiscovered(Math.max(job.getProblemsDiscovered(), touchedProblems.size()));
        job.setSubmissionsDiscovered(job.getSubmissionsDiscovered() + subsProcessed);
        job.setAcceptedSubmissions(job.getAcceptedSubmissions() + acceptedCount);
        job.setJavaSubmissions(job.getJavaSubmissions() + javaCount);
        job.setCodesExtracted(job.getCodesExtracted() + codesExtracted);
        importJobRepository.save(job);
        return queuedAnalyses;
    }

    private void attachTopicTags(Problem savedProblem, List<String> topicTags) {
        if (topicTags == null) return;
        for (String tag : topicTags) {
            TopicNormalizer.toCanonicalSlug(tag)
                    .flatMap(topicRepository::findBySlug)
                    .or(() -> topicRepository.findByNameIgnoreCase(tag.trim()))
                    .ifPresent(topic -> {
                        ProblemTopicId ptId = new ProblemTopicId(savedProblem.getId(), topic.getId());
                        if (!problemTopicRepository.existsById(ptId)) {
                            problemTopicRepository.save(new ProblemTopic(savedProblem, topic, TopicSource.LEETCODE));
                        }
                    });
        }
    }

    private void updatePrimarySubmissionIfAppropriate(Problem problem, Submission candidate) {
        if (problem.getPrimarySubmissionId() == null) {
            problem.setPrimarySubmissionId(candidate.getId());
            problemRepository.save(problem);
            return;
        }
        submissionRepository.findById(problem.getPrimarySubmissionId()).ifPresent(current -> {
            boolean candidateHasCode = candidate.getSourceCode() != null && !candidate.getSourceCode().isBlank();
            boolean currentHasCode = current.getSourceCode() != null && !current.getSourceCode().isBlank();
            boolean candidateIsJava = "java".equalsIgnoreCase(candidate.getLanguage());
            boolean currentIsJava = "java".equalsIgnoreCase(current.getLanguage());

            if (!currentHasCode && candidateHasCode) {
                problem.setPrimarySubmissionId(candidate.getId());
                problemRepository.save(problem);
            } else if (candidateHasCode && candidateIsJava && !currentIsJava) {
                problem.setPrimarySubmissionId(candidate.getId());
                problemRepository.save(problem);
            } else if (candidateHasCode && candidateIsJava && currentIsJava
                    && candidate.getSubmittedAt() != null && current.getSubmittedAt() != null
                    && candidate.getSubmittedAt().isAfter(current.getSubmittedAt())) {
                problem.setPrimarySubmissionId(candidate.getId());
                problemRepository.save(problem);
            }
        });
    }

    private ImportJobResponse toResponse(ImportJob job, boolean requiresExt, String guidance) {
        int pending = Math.max(0, job.getCodesExtracted() - job.getAnalysesCompleted() - job.getAnalysesFailed());
        String effectiveError = job.getErrorMessage();
        if ((effectiveError == null || effectiveError.isBlank()) && job.getAnalysesFailed() > 0) {
            effectiveError = codeAnalysisRepository.findByProblemUserIdAndStatus(job.getUser().getId(), AnalysisStatus.FAILED)
                    .stream().findFirst().map(CodeAnalysis::getErrorMessage).orElse(null);
        }
        return new ImportJobResponse(
                job.getId(),
                job.getLeetcodeUsername(),
                job.getSourceType().name(),
                job.getStatus().name(),
                job.isProfileVerified(),
                job.getProfileTotalSolved(),
                job.getProblemsDiscovered(),
                job.getProblemsImported(),
                job.getSubmissionsDiscovered(),
                job.getAcceptedSubmissions(),
                job.getJavaSubmissions(),
                job.getCodesExtracted(),
                job.getAnalysesCompleted(),
                job.getAnalysesFailed(),
                pending,
                new StageSummary(
                        job.getStageAStatus(),
                        job.getStageBStatus(),
                        job.getStageCStatus(),
                        job.getStageDStatus(),
                        job.getStageEStatus(),
                        job.getStageFStatus()
                ),
                effectiveError,
                requiresExt,
                guidance,
                job.getStartedAt(),
                job.getCompletedAt()
        );
    }
}
