package com.dsavault.repository;

import com.dsavault.domain.entity.PersonalNote;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface PersonalNoteRepository extends JpaRepository<PersonalNote, UUID> {
    Optional<PersonalNote> findByProblemIdAndUserId(UUID problemId, UUID userId);
}
