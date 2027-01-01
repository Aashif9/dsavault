package com.dsavault.repository;

import com.dsavault.domain.entity.ProblemTopic;
import com.dsavault.domain.entity.ProblemTopicId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;

public interface ProblemTopicRepository extends JpaRepository<ProblemTopic, ProblemTopicId> {
    @Query("SELECT pt FROM ProblemTopic pt JOIN FETCH pt.topic WHERE pt.problem.id = :problemId")
    List<ProblemTopic> findByProblemId(@Param("problemId") UUID problemId);
    void deleteByProblemId(UUID problemId);

    @Query("SELECT pt.topic.name, pt.topic.slug, COUNT(DISTINCT pt.problem.id) FROM ProblemTopic pt WHERE pt.problem.user.id = :userId GROUP BY pt.topic.name, pt.topic.slug ORDER BY COUNT(DISTINCT pt.problem.id) DESC")
    List<Object[]> countProblemsByTopicForUser(@Param("userId") UUID userId);

    @Query("SELECT pt.problem.id FROM ProblemTopic pt WHERE pt.problem.user.id = :userId AND pt.topic.slug = :slug")
    List<UUID> findProblemIdsByUserAndTopicSlug(@Param("userId") UUID userId, @Param("slug") String slug);
}
