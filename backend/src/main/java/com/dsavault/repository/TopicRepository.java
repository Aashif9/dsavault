package com.dsavault.repository;

import com.dsavault.domain.entity.Topic;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface TopicRepository extends JpaRepository<Topic, UUID> {
    Optional<Topic> findBySlug(String slug);
    Optional<Topic> findByNameIgnoreCase(String name);
}
