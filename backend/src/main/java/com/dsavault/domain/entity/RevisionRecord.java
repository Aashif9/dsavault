package com.dsavault.domain.entity;

import com.dsavault.domain.enums.RevisionStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "revision_records")
public class RevisionRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "problem_id", nullable = false)
    private Problem problem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RevisionStatus status;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "revised_at", nullable = false)
    private Instant revisedAt;

    @PrePersist
    void onCreate() {
        if (this.revisedAt == null) {
            this.revisedAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public Problem getProblem() { return problem; }
    public void setProblem(Problem problem) { this.problem = problem; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public RevisionStatus getStatus() { return status; }
    public void setStatus(RevisionStatus status) { this.status = status; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Instant getRevisedAt() { return revisedAt; }
    public void setRevisedAt(Instant revisedAt) { this.revisedAt = revisedAt; }
}
