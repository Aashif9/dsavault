package com.dsavault.service;

import com.dsavault.domain.entity.*;
import com.dsavault.domain.enums.AnalysisStatus;
import com.dsavault.domain.enums.RevisionStatus;
import com.dsavault.dto.ProblemDto.ProblemSummaryDto;
import com.dsavault.repository.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class DashboardService {

    private final ProblemRepository problemRepository;
    private final SubmissionRepository submissionRepository;
    private final CodeAnalysisRepository codeAnalysisRepository;
    private final ProblemTopicRepository problemTopicRepository;
    private final TopicRepository topicRepository;
    private final LeetCodeProfileRepository profileRepository;
    private final ProblemService problemService;

    public DashboardService(
            ProblemRepository problemRepository,
            SubmissionRepository submissionRepository,
            CodeAnalysisRepository codeAnalysisRepository,
            ProblemTopicRepository problemTopicRepository,
            TopicRepository topicRepository,
            LeetCodeProfileRepository profileRepository,
            ProblemService problemService) {
        this.problemRepository = problemRepository;
        this.submissionRepository = submissionRepository;
        this.codeAnalysisRepository = codeAnalysisRepository;
        this.problemTopicRepository = problemTopicRepository;
        this.topicRepository = topicRepository;
        this.profileRepository = profileRepository;
        this.problemService = problemService;
    }

    public record TopicCount(String name, String slug, long count) {}
    public record PatternCount(String pattern, long count) {}

    public record DashboardResponse(
            long totalImportedProblems,
            long totalAcceptedSolutions,
            long totalUniqueProblems,
            long totalAnalyzedProblems,
            long pendingAiAnalyses,
            long failedAiAnalyses,
            long identifiedDsaPatterns,
            long problemsRequiringRevision,
            long difficultProblemsCount,
            long problemsWithMultipleAccepted,
            double revisionCompletionRate,
            String connectedUsername,
            List<TopicCount> topicDistribution,
            List<PatternCount> patternFrequency,
            List<TopicCount> lowCoverageTopics,
            List<ProblemSummaryDto> recentlyImported,
            List<ProblemSummaryDto> recentlyRevised
    ) {}

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard(User user) {
        UUID userId = user.getId();
        long uniqueProblems = problemRepository.countByUserId(userId);
        long acceptedSolutions = submissionRepository.countByUserIdAndStatusIgnoreCase(userId, "Accepted");
        long analyzed = codeAnalysisRepository.countLatestByProblemUserIdAndStatus(userId, AnalysisStatus.COMPLETED);
        long pending = codeAnalysisRepository.countLatestByProblemUserIdAndStatus(userId, AnalysisStatus.PENDING)
                + codeAnalysisRepository.countLatestByProblemUserIdAndStatus(userId, AnalysisStatus.PROCESSING);
        long failed = codeAnalysisRepository.countLatestByProblemUserIdAndStatus(userId, AnalysisStatus.FAILED);
        List<String> distinctPatterns = codeAnalysisRepository.findDistinctPatternsByUserId(userId);
        long requiringRevision = problemRepository.countByUserIdAndRevisionStatusIn(
                userId, List.of(RevisionStatus.NOT_REVISED, RevisionStatus.NEED_REVISION, RevisionStatus.DIFFICULT));
        long difficultCount = problemRepository.countByUserIdAndDifficultTrue(userId);

        long masteredOrUnderstood = problemRepository.countByUserIdAndRevisionStatusIn(
                userId, List.of(RevisionStatus.UNDERSTOOD, RevisionStatus.MASTERED));
        double completionRate = uniqueProblems > 0 ? Math.round((masteredOrUnderstood * 1000.0) / uniqueProblems) / 10.0 : 0.0;

        // Count problems with multiple accepted submissions
        List<Submission> allSubs = submissionRepository.findByUserId(userId);
        Map<UUID, Long> acceptedPerProblem = new HashMap<>();
        for (Submission s : allSubs) {
            if ("Accepted".equalsIgnoreCase(s.getStatus())) {
                acceptedPerProblem.merge(s.getProblem().getId(), 1L, Long::sum);
            }
        }
        long multipleAccepted = acceptedPerProblem.values().stream().filter(c -> c > 1).count();

        // Topic distribution
        Map<String, Long> topicCountMap = new HashMap<>();
        List<TopicCount> topicDist = new ArrayList<>();
        for (Object[] row : problemTopicRepository.countProblemsByTopicForUser(userId)) {
            String name = (String) row[0];
            String slug = (String) row[1];
            long count = ((Number) row[2]).longValue();
            topicDist.add(new TopicCount(name, slug, count));
            topicCountMap.put(slug, count);
        }

        // Coverage indicators (topics with 0 or few imported problems — explicitly not a weakness claim)
        List<TopicCount> lowCoverage = topicRepository.findAll().stream()
                .map(t -> new TopicCount(t.getName(), t.getSlug(), topicCountMap.getOrDefault(t.getSlug(), 0L)))
                .filter(tc -> tc.count() < 3)
                .sorted(Comparator.comparingLong(TopicCount::count))
                .limit(8)
                .toList();

        // Pattern frequency
        Map<String, Long> patternMap = new HashMap<>();
        for (CodeAnalysis ca : codeAnalysisRepository.findCompletedWithProblemByUserId(userId)) {
            if (ca.getDsaPattern() != null && !ca.getDsaPattern().isBlank()) {
                patternMap.merge(ca.getDsaPattern().trim(), 1L, Long::sum);
            }
        }
        List<PatternCount> patternFreq = patternMap.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new PatternCount(e.getKey(), e.getValue()))
                .toList();

        List<ProblemSummaryDto> recentImported = problemRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 6))
                .getContent().stream().map(problemService::toSummary).toList();

        List<ProblemSummaryDto> recentRevised = problemRepository
                .findByUserIdAndLastRevisedAtIsNotNullOrderByLastRevisedAtDesc(userId, PageRequest.of(0, 6))
                .getContent().stream().map(problemService::toSummary).toList();

        String connectedUser = profileRepository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .findFirst().map(LeetCodeProfile::getUsername).orElse(null);

        return new DashboardResponse(
                uniqueProblems,
                acceptedSolutions,
                uniqueProblems,
                analyzed,
                pending,
                failed,
                distinctPatterns.size(),
                requiringRevision,
                difficultCount,
                multipleAccepted,
                completionRate,
                connectedUser,
                topicDist,
                patternFreq,
                lowCoverage,
                recentImported,
                recentRevised
        );
    }
}
