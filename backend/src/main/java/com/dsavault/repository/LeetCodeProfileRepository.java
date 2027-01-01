package com.dsavault.repository;

import com.dsavault.domain.entity.LeetCodeProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeetCodeProfileRepository extends JpaRepository<LeetCodeProfile, UUID> {
    Optional<LeetCodeProfile> findByUserIdAndUsernameIgnoreCase(UUID userId, String username);
    List<LeetCodeProfile> findByUserIdOrderByUpdatedAtDesc(UUID userId);
}
