package com.dsavault.domain.entity;

import com.dsavault.domain.enums.ImportJobStatus;
import com.dsavault.domain.enums.ImportSourceType;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "import_jobs")
public class ImportJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "leetcode_username", length = 100)
    private String leetcodeUsername;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private ImportSourceType sourceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ImportJobStatus status = ImportJobStatus.PENDING;

    @Column(name = "profile_verified", nullable = false)
    private boolean profileVerified;

    @Column(name = "profile_total_solved", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int profileTotalSolved;

    @Column(name = "problems_discovered", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int problemsDiscovered;

    @Column(name = "problems_imported", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int problemsImported;

    @Column(name = "submissions_discovered", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int submissionsDiscovered;

    @Column(name = "accepted_submissions", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int acceptedSubmissions;

    @Column(name = "java_submissions", nullable = false, columnDefinition = "INT DEFAULT 0")
    private int javaSubmissions;

    @Column(name = "codes_extracted", nullable = false)
    private int codesExtracted;

    @Column(name = "analyses_completed", nullable = false)
    private int analysesCompleted;

    @Column(name = "analyses_failed", nullable = false)
    private int analysesFailed;

    @Column(name = "stage_a_status", length = 30)
    private String stageAStatus = "PENDING";

    @Column(name = "stage_b_status", length = 30)
    private String stageBStatus = "PENDING";

    @Column(name = "stage_c_status", length = 30)
    private String stageCStatus = "PENDING";

    @Column(name = "stage_d_status", length = 30)
    private String stageDStatus = "PENDING";

    @Column(name = "stage_e_status", length = 30)
    private String stageEStatus = "PENDING";

    @Column(name = "stage_f_status", length = 30)
    private String stageFStatus = "PENDING";

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    void onCreate() {
        this.startedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getLeetcodeUsername() { return leetcodeUsername; }
    public void setLeetcodeUsername(String leetcodeUsername) { this.leetcodeUsername = leetcodeUsername; }
    public ImportSourceType getSourceType() { return sourceType; }
    public void setSourceType(ImportSourceType sourceType) { this.sourceType = sourceType; }
    public ImportJobStatus getStatus() { return status; }
    public void setStatus(ImportJobStatus status) { this.status = status; }
    public boolean isProfileVerified() { return profileVerified; }
    public void setProfileVerified(boolean profileVerified) { this.profileVerified = profileVerified; }
    public int getProfileTotalSolved() { return profileTotalSolved; }
    public void setProfileTotalSolved(int profileTotalSolved) { this.profileTotalSolved = profileTotalSolved; }
    public int getProblemsDiscovered() { return problemsDiscovered; }
    public void setProblemsDiscovered(int problemsDiscovered) { this.problemsDiscovered = problemsDiscovered; }
    public int getProblemsImported() { return problemsImported; }
    public void setProblemsImported(int problemsImported) { this.problemsImported = problemsImported; }
    public int getSubmissionsDiscovered() { return submissionsDiscovered; }
    public void setSubmissionsDiscovered(int submissionsDiscovered) { this.submissionsDiscovered = submissionsDiscovered; }
    public int getAcceptedSubmissions() { return acceptedSubmissions; }
    public void setAcceptedSubmissions(int acceptedSubmissions) { this.acceptedSubmissions = acceptedSubmissions; }
    public int getJavaSubmissions() { return javaSubmissions; }
    public void setJavaSubmissions(int javaSubmissions) { this.javaSubmissions = javaSubmissions; }
    public int getCodesExtracted() { return codesExtracted; }
    public void setCodesExtracted(int codesExtracted) { this.codesExtracted = codesExtracted; }
    public int getAnalysesCompleted() { return analysesCompleted; }
    public void setAnalysesCompleted(int analysesCompleted) { this.analysesCompleted = analysesCompleted; }
    public int getAnalysesFailed() { return analysesFailed; }
    public void setAnalysesFailed(int analysesFailed) { this.analysesFailed = analysesFailed; }
    public String getStageAStatus() { return stageAStatus; }
    public void setStageAStatus(String stageAStatus) { this.stageAStatus = stageAStatus; }
    public String getStageBStatus() { return stageBStatus; }
    public void setStageBStatus(String stageBStatus) { this.stageBStatus = stageBStatus; }
    public String getStageCStatus() { return stageCStatus; }
    public void setStageCStatus(String stageCStatus) { this.stageCStatus = stageCStatus; }
    public String getStageDStatus() { return stageDStatus; }
    public void setStageDStatus(String stageDStatus) { this.stageDStatus = stageDStatus; }
    public String getStageEStatus() { return stageEStatus; }
    public void setStageEStatus(String stageEStatus) { this.stageEStatus = stageEStatus; }
    public String getStageFStatus() { return stageFStatus; }
    public void setStageFStatus(String stageFStatus) { this.stageFStatus = stageFStatus; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
