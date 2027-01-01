package com.dsavault.domain.entity;

import com.dsavault.domain.enums.AccountStatus;
import com.dsavault.domain.enums.Role;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, unique = true, length = 60)
    private String username;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.USER;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 30)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "legacy_owner", nullable = false)
    private boolean legacyOwner = false;

    @Column(name = "api_token_hash", unique = true, length = 128)
    private String apiTokenHash;

    @Column(name = "api_token_prefix", length = 16)
    private String apiTokenPrefix;

    @Column(name = "preferred_ai_model", nullable = false, length = 80)
    private String preferredAiModel = "gemini-3.5-flash-lite";

    @Column(name = "gemini_api_key", length = 255)
    private String geminiApiKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.fullName == null || this.fullName.isBlank()) {
            this.fullName = (this.displayName != null && !this.displayName.isBlank()) ? this.displayName : "DSA Vault User";
        }
        if (this.displayName == null || this.displayName.isBlank()) {
            this.displayName = this.fullName;
        }
        if (this.role == null) {
            this.role = Role.USER;
        }
        if (this.accountStatus == null) {
            this.accountStatus = AccountStatus.ACTIVE;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getFullName() { return fullName != null ? fullName : displayName; }
    public void setFullName(String fullName) {
        this.fullName = fullName;
        if (fullName != null && !fullName.isBlank()) {
            this.displayName = fullName;
        }
    }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) {
        this.displayName = displayName;
        if (this.fullName == null || this.fullName.isBlank()) {
            this.fullName = displayName;
        }
    }
    public Role getRole() { return role != null ? role : Role.USER; }
    public void setRole(Role role) { this.role = role; }
    public AccountStatus getAccountStatus() { return accountStatus != null ? accountStatus : AccountStatus.ACTIVE; }
    public void setAccountStatus(AccountStatus accountStatus) { this.accountStatus = accountStatus; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public boolean isLegacyOwner() { return legacyOwner; }
    public void setLegacyOwner(boolean legacyOwner) { this.legacyOwner = legacyOwner; }
    public String getApiTokenHash() { return apiTokenHash; }
    public void setApiTokenHash(String apiTokenHash) { this.apiTokenHash = apiTokenHash; }
    public String getApiTokenPrefix() { return apiTokenPrefix; }
    public void setApiTokenPrefix(String apiTokenPrefix) { this.apiTokenPrefix = apiTokenPrefix; }
    public String getPreferredAiModel() { return preferredAiModel; }
    public void setPreferredAiModel(String preferredAiModel) { this.preferredAiModel = preferredAiModel; }
    public String getGeminiApiKey() { return geminiApiKey; }
    public void setGeminiApiKey(String geminiApiKey) { this.geminiApiKey = geminiApiKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
