package com.dsavault.domain.entity;

import com.dsavault.domain.enums.TopicSource;
import jakarta.persistence.*;

@Entity
@Table(name = "problem_topics")
public class ProblemTopic {

    @EmbeddedId
    private ProblemTopicId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("problemId")
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("topicId")
    @JoinColumn(name = "topic_id", nullable = false)
    private Topic topic;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TopicSource source = TopicSource.AI;

    public ProblemTopic() {}

    public ProblemTopic(Problem problem, Topic topic, TopicSource source) {
        this.id = new ProblemTopicId(problem.getId(), topic.getId());
        this.problem = problem;
        this.topic = topic;
        this.source = source;
    }

    public ProblemTopicId getId() { return id; }
    public void setId(ProblemTopicId id) { this.id = id; }
    public Problem getProblem() { return problem; }
    public void setProblem(Problem problem) { this.problem = problem; }
    public Topic getTopic() { return topic; }
    public void setTopic(Topic topic) { this.topic = topic; }
    public TopicSource getSource() { return source; }
    public void setSource(TopicSource source) { this.source = source; }
}
