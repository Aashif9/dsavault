package com.dsavault.repository;

import com.dsavault.domain.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubmissionRepository extends JpaRepository<Submission, UUID> {
    @Query("SELECT s FROM Submission s JOIN FETCH s.problem JOIN FETCH s.user WHERE s.id = :id")
    Optional<Submission> findByIdWithProblemAndUser(@Param("id") UUID id);
    Optional<Submission> findByUserIdAndLeetcodeSubmissionId(UUID userId, String leetcodeSubmissionId);
    List<Submission> findByProblemIdOrderBySubmittedAtDesc(UUID problemId);
    List<Submission> findByUserId(UUID userId);
    long countByUserId(UUID userId);
    long countByUserIdAndStatusIgnoreCase(UUID userId, String status);
    Optional<Submission> findFirstByProblemIdAndLanguageIgnoreCaseAndStatusIgnoreCaseOrderBySubmittedAtDesc(
        UUID problemId, String language, String status);
}
