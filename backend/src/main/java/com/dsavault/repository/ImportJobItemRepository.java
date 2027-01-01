package com.dsavault.repository;

import com.dsavault.domain.entity.ImportJobItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ImportJobItemRepository extends JpaRepository<ImportJobItem, UUID> {
    List<ImportJobItem> findByImportJobId(UUID importJobId);
    List<ImportJobItem> findByImportJobIdAndStatus(UUID importJobId, String status);
}
