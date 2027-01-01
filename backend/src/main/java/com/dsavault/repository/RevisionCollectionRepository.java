package com.dsavault.repository;

import com.dsavault.domain.entity.RevisionCollection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RevisionCollectionRepository extends JpaRepository<RevisionCollection, UUID> {
    List<RevisionCollection> findByUserIdOrderByUpdatedAtDesc(UUID userId);
    Optional<RevisionCollection> findByIdAndUserId(UUID id, UUID userId);
}
