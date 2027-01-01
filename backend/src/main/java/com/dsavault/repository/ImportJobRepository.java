package com.dsavault.repository;

import com.dsavault.domain.entity.ImportJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImportJobRepository extends JpaRepository<ImportJob, UUID> {
    List<ImportJob> findByUserIdOrderByStartedAtDesc(UUID userId);
    Optional<ImportJob> findByIdAndUserId(UUID id, UUID userId);
}
