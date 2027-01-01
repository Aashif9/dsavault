package com.dsavault.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class ProblemTopicId implements Serializable {

    @Column(name = "problem_id")
    private UUID problemId;

    @Column(name = "topic_id")
    private UUID topicId;

    public ProblemTopicId() {}

    public ProblemTopicId(UUID problemId, UUID topicId) {
        this.problemId = problemId;
        this.topicId = topicId;
    }

    public UUID getProblemId() { return problemId; }
    public void setProblemId(UUID problemId) { this.problemId = problemId; }
    public UUID getTopicId() { return topicId; }
    public void setTopicId(UUID topicId) { this.topicId = topicId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ProblemTopicId that)) return false;
        return Objects.equals(problemId, that.problemId) && Objects.equals(topicId, that.topicId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(problemId, topicId);
    }
}
