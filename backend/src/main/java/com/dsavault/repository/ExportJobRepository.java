package com.dsavault.repository;

import com.dsavault.domain.entity.ExportJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ExportJobRepository extends JpaRepository<ExportJob, UUID> {
    List<ExportJob> findTop20ByUserIdOrderByCreatedAtDesc(UUID userId);
}
