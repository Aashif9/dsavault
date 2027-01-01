package com.dsavault.repository;

import com.dsavault.domain.entity.CodeAnalysis;
import com.dsavault.domain.enums.AnalysisStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CodeAnalysisRepository extends JpaRepository<CodeAnalysis, UUID> {
    Optional<CodeAnalysis> findFirstBySubmissionIdOrderByAnalysisVersionDesc(UUID submissionId);
    Optional<CodeAnalysis> findFirstByProblemIdOrderByUpdatedAtDesc(UUID problemId);
    List<CodeAnalysis> findByProblemUserIdAndStatus(UUID userId, AnalysisStatus status);
    long countByProblemUserIdAndStatus(UUID userId, AnalysisStatus status);

    @Query("SELECT c FROM CodeAnalysis c WHERE c.problem.user.id = :userId AND c.status = :status " +
           "AND c.analysisVersion = (SELECT MAX(c2.analysisVersion) FROM CodeAnalysis c2 WHERE c2.submission.id = c.submission.id)")
    List<CodeAnalysis> findLatestByProblemUserIdAndStatus(@Param("userId") UUID userId, @Param("status") AnalysisStatus status);

    @Query("SELECT COUNT(c) FROM CodeAnalysis c WHERE c.problem.user.id = :userId AND c.status = :status " +
           "AND c.analysisVersion = (SELECT MAX(c2.analysisVersion) FROM CodeAnalysis c2 WHERE c2.submission.id = c.submission.id)")
    long countLatestByProblemUserIdAndStatus(@Param("userId") UUID userId, @Param("status") AnalysisStatus status);

    @Query("SELECT DISTINCT c.dsaPattern FROM CodeAnalysis c WHERE c.problem.user.id = :userId AND c.status = 'COMPLETED' AND c.dsaPattern IS NOT NULL")
    List<String> findDistinctPatternsByUserId(@Param("userId") UUID userId);

    @Query("SELECT c FROM CodeAnalysis c JOIN FETCH c.problem p WHERE p.user.id = :userId AND c.status = 'COMPLETED'")
    List<CodeAnalysis> findCompletedWithProblemByUserId(@Param("userId") UUID userId);

    @Query("SELECT c FROM CodeAnalysis c JOIN c.submission s WHERE s.codeHash = :codeHash AND s.user.id = :userId AND c.status = 'COMPLETED' ORDER BY c.analyzedAt DESC")
    List<CodeAnalysis> findCompletedByCodeHashAndUserId(@Param("codeHash") String codeHash, @Param("userId") UUID userId);
}
