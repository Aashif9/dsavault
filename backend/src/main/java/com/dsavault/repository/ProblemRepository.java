package com.dsavault.repository;

import com.dsavault.domain.entity.Problem;
import com.dsavault.domain.enums.RevisionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProblemRepository extends JpaRepository<Problem, UUID>, JpaSpecificationExecutor<Problem> {
    Optional<Problem> findByUserIdAndTitleSlug(UUID userId, String titleSlug);
    Optional<Problem> findByIdAndUserId(UUID id, UUID userId);
    List<Problem> findByUserId(UUID userId);
    long countByUserId(UUID userId);
    long countByUserIdAndRevisionStatusIn(UUID userId, List<RevisionStatus> statuses);
    long countByUserIdAndDifficultTrue(UUID userId);
    Page<Problem> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    Page<Problem> findByUserIdAndLastRevisedAtIsNotNullOrderByLastRevisedAtDesc(UUID userId, Pageable pageable);
    List<Problem> findByUserIdAndNextRevisionAtBeforeOrderByNextRevisionAtAsc(UUID userId, Instant cutoff);
}
