package com.dsavault.repository;

import com.dsavault.domain.entity.RevisionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface RevisionRecordRepository extends JpaRepository<RevisionRecord, UUID> {
    List<RevisionRecord> findByProblemIdOrderByRevisedAtDesc(UUID problemId);
    List<RevisionRecord> findTop20ByUserIdOrderByRevisedAtDesc(UUID userId);
}
