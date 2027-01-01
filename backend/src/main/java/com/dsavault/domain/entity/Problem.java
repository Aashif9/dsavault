package com.dsavault.domain.entity;

import com.dsavault.domain.enums.Difficulty;
import com.dsavault.domain.enums.RevisionStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "problems", uniqueConstraints = {
    @UniqueConstraint(name = "uq_problem_user_slug", columnNames = {"user_id", "title_slug"})
})
public class Problem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "leetcode_id")
    private Integer leetcodeId;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(name = "title_slug", nullable = false, length = 300)
    private String titleSlug;

    @Column(nullable = false, length = 500)
    private String url;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Difficulty difficulty = Difficulty.UNKNOWN;

    @Column(name = "primary_submission_id")
    private UUID primarySubmissionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "revision_status", nullable = false, length = 30)
    private RevisionStatus revisionStatus = RevisionStatus.NOT_REVISED;

    @Column(name = "is_bookmarked", nullable = false)
    private boolean bookmarked;

    @Column(name = "is_difficult", nullable = false)
    private boolean difficult;

    @Column(name = "revision_count", nullable = false)
    private int revisionCount;

    @Column(name = "last_revised_at")
    private Instant lastRevisedAt;

    @Column(name = "next_revision_at")
    private Instant nextRevisionAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public Integer getLeetcodeId() { return leetcodeId; }
    public void setLeetcodeId(Integer leetcodeId) { this.leetcodeId = leetcodeId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getTitleSlug() { return titleSlug; }
    public void setTitleSlug(String titleSlug) { this.titleSlug = titleSlug; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public Difficulty getDifficulty() { return difficulty; }
    public void setDifficulty(Difficulty difficulty) { this.difficulty = difficulty; }
    public UUID getPrimarySubmissionId() { return primarySubmissionId; }
    public void setPrimarySubmissionId(UUID primarySubmissionId) { this.primarySubmissionId = primarySubmissionId; }
    public RevisionStatus getRevisionStatus() { return revisionStatus; }
    public void setRevisionStatus(RevisionStatus revisionStatus) { this.revisionStatus = revisionStatus; }
    public boolean isBookmarked() { return bookmarked; }
    public void setBookmarked(boolean bookmarked) { this.bookmarked = bookmarked; }
    public boolean isDifficult() { return difficult; }
    public void setDifficult(boolean difficult) { this.difficult = difficult; }
    public int getRevisionCount() { return revisionCount; }
    public void setRevisionCount(int revisionCount) { this.revisionCount = revisionCount; }
    public Instant getLastRevisedAt() { return lastRevisedAt; }
    public void setLastRevisedAt(Instant lastRevisedAt) { this.lastRevisedAt = lastRevisedAt; }
    public Instant getNextRevisionAt() { return nextRevisionAt; }
    public void setNextRevisionAt(Instant nextRevisionAt) { this.nextRevisionAt = nextRevisionAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
