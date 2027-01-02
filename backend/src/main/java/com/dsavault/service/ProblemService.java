package com.dsavault.service;

import com.dsavault.domain.entity.*;
import com.dsavault.domain.enums.*;
import com.dsavault.dto.ProblemDto.*;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.*;
import com.dsavault.service.ai.AiAnalysisService;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ProblemService {

    private static final int[] SPACED_REPETITION_DAYS = {1, 3, 7, 14, 30};

    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final CodeAnalysisRepository codeAnalysisRepository;
    private final TopicRepository topicRepository;
    private final ProblemTopicRepository problemTopicRepository;
    private final PersonalNoteRepository personalNoteRepository;
    private final RevisionRecordRepository revisionRecordRepository;
    private final RevisionCollectionRepository collectionRepository;
    private final AiAnalysisService aiAnalysisService;

    public ProblemService(
            ProblemRepository problemRepository,
            SubmissionRepository submissionRepository,
            CodeAnalysisRepository codeAnalysisRepository,
            TopicRepository topicRepository,
            ProblemTopicRepository problemTopicRepository,
            PersonalNoteRepository personalNoteRepository,
            RevisionRecordRepository revisionRecordRepository,
            RevisionCollectionRepository collectionRepository,
            AiAnalysisService aiAnalysisService) {
        this.problemRepository = problemRepository;
        this.submissionRepository = submissionRepository;
        this.codeAnalysisRepository = codeAnalysisRepository;
        this.topicRepository = topicRepository;
        this.problemTopicRepository = problemTopicRepository;
        this.personalNoteRepository = personalNoteRepository;
        this.revisionRecordRepository = revisionRecordRepository;
        this.collectionRepository = collectionRepository;
        this.aiAnalysisService = aiAnalysisService;
    }

    @Transactional(readOnly = true)
    public Page<ProblemSummaryDto> listProblems(
            User user,
            String search,
            String topicSlug,
            String difficulty,
            String approach,
            String analysisStatus,
            String revisionStatus,
            Boolean difficultOnly,
            Boolean dueOnly,
            String sortBy,
            String sortDir,
            int page,
            int size) {

        List<Problem> all = problemRepository.findByUserId(user.getId());
        Set<UUID> topicFilterIds = (topicSlug != null && !topicSlug.isBlank())
                ? new HashSet<>(problemTopicRepository.findProblemIdsByUserAndTopicSlug(user.getId(), topicSlug.trim().toLowerCase()))
                : null;

        Instant now = Instant.now();
        List<ProblemSummaryDto> filtered = new ArrayList<>();
        for (Problem p : all) {
            if (topicFilterIds != null && !topicFilterIds.contains(p.getId())) continue;
            if (difficulty != null && !difficulty.isBlank() && !p.getDifficulty().name().equalsIgnoreCase(difficulty)) continue;
            if (revisionStatus != null && !revisionStatus.isBlank() && !p.getRevisionStatus().name().equalsIgnoreCase(revisionStatus)) continue;
            if (Boolean.TRUE.equals(difficultOnly) && !p.isDifficult()) continue;
            if (Boolean.TRUE.equals(dueOnly) && (p.getNextRevisionAt() == null || p.getNextRevisionAt().isAfter(now))) continue;

            if (search != null && !search.isBlank()) {
                String q = search.trim().toLowerCase();
                boolean titleMatch = p.getTitle().toLowerCase().contains(q) || p.getTitleSlug().toLowerCase().contains(q);
                boolean idMatch = p.getLeetcodeId() != null && String.valueOf(p.getLeetcodeId()).equals(q);
                if (!titleMatch && !idMatch) continue;
            }

            ProblemSummaryDto summary = toSummary(p);
            if (approach != null && !approach.isBlank()) {
                String a = approach.trim().toLowerCase();
                boolean appMatch = (summary.detectedApproach() != null && summary.detectedApproach().toLowerCase().contains(a))
                        || (summary.dsaPattern() != null && summary.dsaPattern().toLowerCase().contains(a));
                if (!appMatch) continue;
            }
            if (analysisStatus != null && !analysisStatus.isBlank() && !summary.analysisStatus().equalsIgnoreCase(analysisStatus)) continue;
            filtered.add(summary);
        }

        Comparator<ProblemSummaryDto> comparator = switch (sortBy != null ? sortBy : "latest") {
            case "difficulty" -> Comparator.comparing(ProblemSummaryDto::difficulty);
            case "revisionDate" -> Comparator.comparing(ProblemSummaryDto::lastRevisedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "title" -> Comparator.comparing(ProblemSummaryDto::title, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(ProblemSummaryDto::lastSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        if (!"asc".equalsIgnoreCase(sortDir)) {
            comparator = comparator.reversed();
        }
        filtered.sort(comparator);

        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        int from = Math.min(safePage * safeSize, filtered.size());
        int to = Math.min(from + safeSize, filtered.size());
        return new PageImpl<>(filtered.subList(from, to), PageRequest.of(safePage, safeSize), filtered.size());
    }

    @Transactional(readOnly = true)
    public ProblemDetailDto getProblemDetail(User user, UUID problemId) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));

        List<TopicTagDto> topics = problemTopicRepository.findByProblemId(p.getId()).stream()
                .map(pt -> new TopicTagDto(pt.getTopic().getId(), pt.getTopic().getName(), pt.getTopic().getSlug(), pt.getSource().name()))
                .toList();

        List<SubmissionDto> submissions = submissionRepository.findByProblemIdOrderBySubmittedAtDesc(p.getId()).stream()
                .map(s -> new SubmissionDto(s.getId(), s.getLeetcodeSubmissionId(), s.getLanguage(), s.getStatus(),
                        s.getRuntime(), s.getMemory(), s.getSourceCode(), s.getSubmittedAt()))
                .toList();

        UUID targetSubId = p.getPrimarySubmissionId() != null
                ? p.getPrimarySubmissionId()
                : (submissions.isEmpty() ? null : submissions.get(0).id());

        CodeAnalysisDto analysisDto = targetSubId != null
                ? codeAnalysisRepository.findFirstBySubmissionIdOrderByAnalysisVersionDesc(targetSubId).map(this::toAnalysisDto).orElse(null)
                : null;

        String notes = personalNoteRepository.findByProblemIdAndUserId(p.getId(), user.getId())
                .map(PersonalNote::getContent).orElse("");

        List<RevisionRecordDto> history = revisionRecordRepository.findByProblemIdOrderByRevisedAtDesc(p.getId()).stream()
                .map(r -> new RevisionRecordDto(r.getId(), r.getStatus().name(), r.getNotes(), r.getRevisedAt()))
                .toList();

        List<RelatedProblemDto> related = findRelatedProblems(user.getId(), p.getId(), analysisDto != null ? analysisDto.dsaPattern() : null);

        return new ProblemDetailDto(
                p.getId(), p.getLeetcodeId(), p.getTitle(), p.getTitleSlug(), p.getUrl(),
                p.getDifficulty().name(), p.getPrimarySubmissionId(), p.getRevisionStatus().name(),
                p.isBookmarked(), p.isDifficult(), p.getRevisionCount(), p.getLastRevisedAt(), p.getNextRevisionAt(),
                topics, submissions, analysisDto, notes, history, related
        );
    }

    @Transactional
    public ProblemDetailDto updateRevision(User user, UUID problemId, UpdateRevisionRequest req) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));

        if (req.bookmarked() != null) p.setBookmarked(req.bookmarked());
        if (req.difficult() != null) p.setDifficult(req.difficult());

        if (req.revisionStatus() != null && !req.revisionStatus().isBlank()) {
            RevisionStatus status = RevisionStatus.valueOf(req.revisionStatus().trim().toUpperCase());
            p.setRevisionStatus(status);
            p.setLastRevisedAt(Instant.now());
            p.setRevisionCount(p.getRevisionCount() + 1);
            if (status == RevisionStatus.DIFFICULT) {
                p.setDifficult(true);
            }

            if (req.nextRevisionOverride() != null) {
                p.setNextRevisionAt(req.nextRevisionOverride());
            } else if (status == RevisionStatus.MASTERED) {
                p.setNextRevisionAt(Instant.now().plus(30, ChronoUnit.DAYS));
            } else {
                int idx = Math.min(Math.max(0, p.getRevisionCount() - 1), SPACED_REPETITION_DAYS.length - 1);
                p.setNextRevisionAt(Instant.now().plus(SPACED_REPETITION_DAYS[idx], ChronoUnit.DAYS));
            }

            RevisionRecord record = new RevisionRecord();
            record.setProblem(p);
            record.setUser(user);
            record.setStatus(status);
            record.setNotes(req.revisionNotes());
            revisionRecordRepository.save(record);
        } else if (req.nextRevisionOverride() != null) {
            p.setNextRevisionAt(req.nextRevisionOverride());
        }

        problemRepository.save(p);
        return getProblemDetail(user, problemId);
    }

    @Transactional
    public void updateNotes(User user, UUID problemId, UpdateNotesRequest req) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
        PersonalNote note = personalNoteRepository.findByProblemIdAndUserId(p.getId(), user.getId())
                .orElseGet(() -> {
                    PersonalNote n = new PersonalNote();
                    n.setProblem(p);
                    n.setUser(user);
                    return n;
                });
        note.setContent(req.content() != null ? req.content() : "");
        personalNoteRepository.save(note);
    }

    @Transactional
    public ProblemDetailDto setPrimarySubmission(User user, UUID problemId, UUID submissionId) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
        Submission sub = submissionRepository.findById(submissionId)
                .filter(s -> s.getProblem().getId().equals(problemId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Submission not found for problem"));
        p.setPrimarySubmissionId(sub.getId());
        problemRepository.save(p);
        return getProblemDetail(user, problemId);
    }

    @Transactional
    public ProblemDetailDto updateTopics(User user, UUID problemId, UpdateTopicsRequest req) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
        problemTopicRepository.deleteByProblemId(p.getId());
        if (req.topicSlugs() != null) {
            for (String slug : req.topicSlugs()) {
                topicRepository.findBySlug(slug.trim().toLowerCase()).ifPresent(topic ->
                        problemTopicRepository.save(new ProblemTopic(p, topic, TopicSource.MANUAL)));
            }
        }
        return getProblemDetail(user, problemId);
    }

    @Transactional
    public CodeAnalysisDto updateAnalysis(User user, UUID problemId, UpdateAnalysisRequest req) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
        UUID subId = p.getPrimarySubmissionId();
        CodeAnalysis a = (subId != null
                ? codeAnalysisRepository.findFirstBySubmissionIdOrderByAnalysisVersionDesc(subId)
                : codeAnalysisRepository.findFirstByProblemIdOrderByUpdatedAtDesc(p.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No analysis found for this problem"));

        if (req.intuition() != null) a.setIntuition(req.intuition());
        if (req.detectedApproach() != null) a.setDetectedApproach(req.detectedApproach());
        if (req.dsaPattern() != null) a.setDsaPattern(req.dsaPattern());
        if (req.stepByStep() != null) a.setStepByStep(req.stepByStep());
        if (req.timeComplexity() != null) a.setTimeComplexity(req.timeComplexity());
        if (req.spaceComplexity() != null) a.setSpaceComplexity(req.spaceComplexity());
        if (req.edgeCases() != null) a.setEdgeCases(req.edgeCases());
        if (req.commonMistakes() != null) a.setCommonMistakes(req.commonMistakes());
        if (req.revisionSummary() != null) a.setRevisionSummary(req.revisionSummary());

        return toAnalysisDto(codeAnalysisRepository.save(a));
    }

    @Transactional
    public CodeAnalysisDto triggerAnalysis(User user, UUID problemId, boolean force) {
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
        List<Submission> subs = submissionRepository.findByProblemIdOrderBySubmittedAtDesc(p.getId());
        if (subs.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "No submissions available for this problem");
        }
        Submission target = p.getPrimarySubmissionId() != null
                ? subs.stream().filter(s -> s.getId().equals(p.getPrimarySubmissionId())).findFirst().orElse(subs.get(0))
                : subs.get(0);

        aiAnalysisService.clearCancellation(user.getId());
        CodeAnalysis analysis = aiAnalysisService.enqueueSubmissionAnalysis(target, force);
        if (analysis.getStatus() == AnalysisStatus.PENDING) {
            analysis = aiAnalysisService.processAnalysisSync(analysis.getId(), user.getPreferredAiModel(), null);
        }
        return toAnalysisDto(analysis);
    }

    @Transactional(readOnly = true)
    public List<ApproachGroupDto> getApproachGroups(User user) {
        List<CodeAnalysis> completed = codeAnalysisRepository.findCompletedWithProblemByUserId(user.getId());
        Map<String, List<Problem>> grouped = new LinkedHashMap<>();
        for (CodeAnalysis ca : completed) {
            Problem prob = ca.getProblem();
            Set<String> groupNames = new LinkedHashSet<>();

            if (ca.getDsaPattern() != null && !ca.getDsaPattern().isBlank()) {
                groupNames.add(TopicNormalizer.normalizeDisplayName(ca.getDsaPattern()));
            }
            if (ca.getSecondaryTechnique() != null && !ca.getSecondaryTechnique().isBlank()) {
                TopicNormalizer.toCanonicalSlug(ca.getSecondaryTechnique())
                        .ifPresent(s -> groupNames.add(TopicNormalizer.normalizeDisplayName(s)));
            }
            for (ProblemTopic pt : problemTopicRepository.findByProblemId(prob.getId())) {
                groupNames.add(pt.getTopic().getName());
            }
            if (groupNames.isEmpty()) {
                groupNames.add("General");
            }

            for (String pattern : groupNames) {
                grouped.computeIfAbsent(pattern, k -> new ArrayList<>());
                if (grouped.get(pattern).stream().noneMatch(p -> p.getId().equals(prob.getId()))) {
                    grouped.get(pattern).add(prob);
                }
            }
        }

        List<ApproachGroupDto> result = new ArrayList<>();
        for (var entry : grouped.entrySet()) {
            String patternName = entry.getKey();
            String slug = patternName.toLowerCase().replaceAll("[^a-z0-9]+", "-");
            Optional<Topic> topicMeta = topicRepository.findByNameIgnoreCase(patternName)
                    .or(() -> topicRepository.findBySlug(slug));
            List<ProblemSummaryDto> summaries = entry.getValue().stream().map(this::toSummary).toList();
            result.add(new ApproachGroupDto(
                    patternName,
                    slug,
                    summaries.size(),
                    topicMeta.map(Topic::getDescription).orElse("Problems sharing the " + patternName + " algorithmic pattern."),
                    topicMeta.map(Topic::getWhenToUse).orElse("Use when problem structure matches " + patternName + " invariants."),
                    topicMeta.map(Topic::getHowToRecognize).orElse("Look for recurring state transitions and constraints suited to " + patternName + "."),
                    summaries
            ));
        }
        result.sort(Comparator.comparingInt(ApproachGroupDto::problemCount).reversed());
        return result;
    }

    @Transactional(readOnly = true)
    public List<RevisionCollectionDto> listCollections(User user) {
        return collectionRepository.findByUserIdOrderByUpdatedAtDesc(user.getId()).stream()
                .map(c -> new RevisionCollectionDto(
                        c.getId(), c.getName(), c.getDescription(), c.getProblems().size(),
                        c.getProblems().stream().map(Problem::getId).toList(), c.getUpdatedAt()))
                .toList();
    }

    @Transactional
    public RevisionCollectionDto createCollection(User user, CreateCollectionRequest req) {
        RevisionCollection c = new RevisionCollection();
        c.setUser(user);
        c.setName(req.name().trim());
        c.setDescription(req.description());
        if (req.problemIds() != null) {
            for (UUID pid : req.problemIds()) {
                problemRepository.findByIdAndUserId(pid, user.getId()).ifPresent(c.getProblems()::add);
            }
        }
        c = collectionRepository.save(c);
        return new RevisionCollectionDto(
                c.getId(), c.getName(), c.getDescription(), c.getProblems().size(),
                c.getProblems().stream().map(Problem::getId).toList(), c.getUpdatedAt());
    }

    @Transactional
    public RevisionCollectionDto addProblemToCollection(User user, UUID collectionId, UUID problemId) {
        RevisionCollection c = collectionRepository.findByIdAndUserId(collectionId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Collection not found"));
        Problem p = problemRepository.findByIdAndUserId(problemId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Problem not found"));
        c.getProblems().add(p);
        c = collectionRepository.save(c);
        return new RevisionCollectionDto(
                c.getId(), c.getName(), c.getDescription(), c.getProblems().size(),
                c.getProblems().stream().map(Problem::getId).toList(), c.getUpdatedAt());
    }

    @Transactional
    public RevisionCollectionDto removeProblemFromCollection(User user, UUID collectionId, UUID problemId) {
        RevisionCollection c = collectionRepository.findByIdAndUserId(collectionId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Collection not found"));
        c.getProblems().removeIf(p -> p.getId().equals(problemId));
        c = collectionRepository.save(c);
        return new RevisionCollectionDto(
                c.getId(), c.getName(), c.getDescription(), c.getProblems().size(),
                c.getProblems().stream().map(Problem::getId).toList(), c.getUpdatedAt());
    }

    public ProblemSummaryDto toSummary(Problem p) {
        List<TopicTagDto> topics = problemTopicRepository.findByProblemId(p.getId()).stream()
                .map(pt -> new TopicTagDto(pt.getTopic().getId(), pt.getTopic().getName(), pt.getTopic().getSlug(), pt.getSource().name()))
                .toList();
        List<Submission> subs = submissionRepository.findByProblemIdOrderBySubmittedAtDesc(p.getId());
        Submission primary = p.getPrimarySubmissionId() != null
                ? subs.stream().filter(s -> s.getId().equals(p.getPrimarySubmissionId())).findFirst().orElse(subs.isEmpty() ? null : subs.get(0))
                : (subs.isEmpty() ? null : subs.get(0));

        Optional<CodeAnalysis> analysisOpt = primary != null
                ? codeAnalysisRepository.findFirstBySubmissionIdOrderByAnalysisVersionDesc(primary.getId())
                : codeAnalysisRepository.findFirstByProblemIdOrderByUpdatedAtDesc(p.getId());

        return new ProblemSummaryDto(
                p.getId(),
                p.getLeetcodeId(),
                p.getTitle(),
                p.getTitleSlug(),
                p.getUrl(),
                p.getDifficulty().name(),
                topics,
                analysisOpt.map(CodeAnalysis::getDetectedApproach).orElse(null),
                analysisOpt.map(CodeAnalysis::getDsaPattern).orElse(null),
                primary != null ? primary.getLanguage() : "java",
                analysisOpt.map(a -> a.getStatus().name()).orElse("PENDING"),
                p.getRevisionStatus().name(),
                p.isBookmarked(),
                p.isDifficult(),
                subs.size(),
                primary != null ? primary.getSubmittedAt() : null,
                p.getLastRevisedAt(),
                p.getNextRevisionAt()
        );
    }

    private List<RelatedProblemDto> findRelatedProblems(UUID userId, UUID currentProblemId, String pattern) {
        if (pattern == null || pattern.isBlank()) return List.of();
        return codeAnalysisRepository.findCompletedWithProblemByUserId(userId).stream()
                .filter(ca -> !ca.getProblem().getId().equals(currentProblemId))
                .filter(ca -> pattern.equalsIgnoreCase(ca.getDsaPattern()))
                .limit(6)
                .map(ca -> new RelatedProblemDto(
                        ca.getProblem().getId(),
                        ca.getProblem().getLeetcodeId(),
                        ca.getProblem().getTitle(),
                        ca.getProblem().getTitleSlug(),
                        ca.getProblem().getDifficulty().name(),
                        ca.getDetectedApproach(),
                        ca.getTimeComplexity()
                ))
                .toList();
    }

    private CodeAnalysisDto toAnalysisDto(CodeAnalysis a) {
        return new CodeAnalysisDto(
                a.getId(), a.getSubmission().getId(), a.getStatus().name(), a.getAiModel(), a.getAnalysisVersion(),
                a.getProblemUnderstanding(), a.getDetectedApproach(), a.getSecondaryTechnique(),
                a.getDataStructuresUsed(), a.getDsaPattern(), a.getIntuition(), a.getStepByStep(),
                a.getWhyItWorks(), a.getBruteForce(), a.getIsOptimal(), a.getOptimizedApproach(), a.getTimeComplexity(),
                a.getTimeComplexityExplanation(), a.getSpaceComplexity(), a.getSpaceComplexityExplanation(),
                a.getEdgeCases(), a.getCodeWalkthrough(), a.getCommonMistakes(), a.getRevisionSummary(),
                a.getRelatedPatterns(), a.getInputTokens(), a.getOutputTokens(), a.getTotalTokens(),
                a.getErrorMessage(), a.getAnalyzedAt()
        );
    }
}
