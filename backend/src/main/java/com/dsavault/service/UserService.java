package com.dsavault.service;

import com.dsavault.domain.entity.PasswordResetToken;
import com.dsavault.domain.entity.RefreshToken;
import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.AccountStatus;
import com.dsavault.domain.enums.Role;
import com.dsavault.dto.AuthDto.*;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.PasswordResetTokenRepository;
import com.dsavault.repository.RefreshTokenRepository;
import com.dsavault.repository.UserRepository;
import com.dsavault.security.JwtService;
import com.dsavault.security.LoginRateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class UserService {

    public static final List<String> SUPPORTED_AI_MODELS = List.of(
            "gemini-3.5-flash-lite",
            "gemini-3-flash-preview",
            "gemini-3.8-flash",
            "gemini-2.5-flash"
    );

    public record AuthSession(AuthResponse response, String rawRefreshToken, long refreshExpirationSeconds) {}

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;
    private final JdbcTemplate jdbcTemplate;
    private final long refreshExpirationMs;
    private final boolean devResetPreview;
    private final SecureRandom secureRandom = new SecureRandom();

    public UserService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LoginRateLimiter loginRateLimiter,
            JdbcTemplate jdbcTemplate,
            @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs,
            @Value("${app.auth.dev-reset-preview:false}") boolean devResetPreview) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
        this.jdbcTemplate = jdbcTemplate;
        this.refreshExpirationMs = refreshExpirationMs;
        this.devResetPreview = devResetPreview;
    }

    @Transactional
    public User getOrCreateDefaultLocalUser() {
        return userRepository.findByEmailIgnoreCase("local@dsavault.local")
                .orElseGet(() -> {
                    User u = new User();
                    u.setFullName("Local Vault");
                    u.setUsername("local_vault");
                    u.setEmail("local@dsavault.local");
                    u.setPasswordHash(passwordEncoder.encode("local-vault"));
                    u.setDisplayName("Local Vault");
                    u.setRole(Role.USER);
                    u.setAccountStatus(AccountStatus.ACTIVE);
                    u.setLegacyOwner(true);
                    u.setPreferredAiModel("gemini-3.5-flash-lite");
                    return userRepository.save(u);
                });
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        return register(req, null, null).response();
    }

    @Transactional
    public AuthSession register(RegisterRequest req, String userAgent, String ipAddress) {
        if (!req.password().equals(req.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Passwords do not match");
        }
        String normalizedEmail = req.email().trim().toLowerCase();
        String normalizedUsername = req.username().trim();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ApiException(HttpStatus.CONFLICT, "This username is already taken");
        }

        User user = new User();
        user.setFullName(req.fullName().trim());
        user.setUsername(normalizedUsername);
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(Role.USER); // Public registration is strictly USER
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setPreferredAiModel("gemini-3.5-flash-lite");
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        return createSession(user, UUID.randomUUID(), userAgent, ipAddress);
    }

    @Transactional
    public AuthSession login(LoginRequest req, String userAgent, String ipAddress) {
        String identifier = req.identifier().trim();
        String rateKey = (ipAddress != null ? ipAddress : "unknown") + ":" + identifier.toLowerCase();
        loginRateLimiter.checkAllowed(rateKey);

        User user = userRepository.findByEmailIgnoreCase(identifier)
                .or(() -> userRepository.findByUsernameIgnoreCase(identifier))
                .orElse(null);

        if (user == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(rateKey);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email/username or password");
        }

        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Account is " + user.getAccountStatus().name().toLowerCase());
        }

        loginRateLimiter.clear(rateKey);
        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);

        return createSession(user, UUID.randomUUID(), userAgent, ipAddress);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthSession refresh(String rawRefreshToken, String userAgent, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token is missing");
        }
        String hash = JwtService.sha256Hex(rawRefreshToken.trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null) {
            // Token reuse detected — revoke entire token family
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token was already used or revoked");
        }
        if (existing.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token expired");
        }

        User user = existing.getUser();
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Account is " + user.getAccountStatus().name().toLowerCase());
        }

        AuthSession nextSession = createSession(user, existing.getFamilyId(), userAgent, ipAddress);
        existing.setRevokedAt(now);
        existing.setReplacedByTokenHash(JwtService.sha256Hex(nextSession.rawRefreshToken()));
        refreshTokenRepository.save(existing);

        return nextSession;
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String hash = JwtService.sha256Hex(rawRefreshToken.trim());
        refreshTokenRepository.findByTokenHash(hash).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public Map<String, Object> forgotPassword(ForgotPasswordRequest req) {
        String email = req.email().trim().toLowerCase();
        var userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) {
            return Map.of("message", "If an account with that email exists, password reset instructions have been generated.");
        }
        User user = userOpt.get();
        Instant now = Instant.now();
        passwordResetTokenRepository.invalidateAllForUser(user.getId(), now);

        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        resetToken.setTokenHash(JwtService.sha256Hex(rawToken));
        resetToken.setExpiresAt(now.plusSeconds(900)); // 15 minutes
        passwordResetTokenRepository.save(resetToken);

        if (devResetPreview) {
            return Map.of(
                    "message", "If an account with that email exists, password reset instructions have been generated.",
                    "resetToken", rawToken
            );
        }
        return Map.of("message", "If an account with that email exists, password reset instructions have been generated.");
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        if (!req.newPassword().equals(req.confirmPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Passwords do not match");
        }
        String hash = JwtService.sha256Hex(req.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid or expired password reset token"));

        Instant now = Instant.now();
        if (resetToken.getUsedAt() != null || resetToken.getExpiresAt().isBefore(now)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid or expired password reset token");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);
        refreshTokenRepository.revokeAllForUser(user.getId(), now);
    }

    @Transactional
    public Map<String, Object> claimLegacyVault(User targetUser) {
        User legacy = userRepository.findByEmailIgnoreCase("local@dsavault.local")
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No legacy local vault found"));
        if (legacy.getId().equals(targetUser.getId())) {
            return Map.of("migratedProblems", 0, "message", "Already owned by this account");
        }
        if (!legacy.isLegacyOwner()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Legacy vault is not eligible for migration");
        }
        UUID fromId = legacy.getId();
        UUID toId = targetUser.getId();

        int problems = jdbcTemplate.update("UPDATE problems SET user_id = ? WHERE user_id = ?", toId, fromId);
        int submissions = jdbcTemplate.update("UPDATE submissions SET user_id = ? WHERE user_id = ?", toId, fromId);
        jdbcTemplate.update("UPDATE leetcode_profiles SET user_id = ? WHERE user_id = ?", toId, fromId);
        jdbcTemplate.update("UPDATE revision_records SET user_id = ? WHERE user_id = ?", toId, fromId);
        jdbcTemplate.update("UPDATE personal_notes SET user_id = ? WHERE user_id = ?", toId, fromId);
        jdbcTemplate.update("UPDATE revision_collections SET user_id = ? WHERE user_id = ?", toId, fromId);
        jdbcTemplate.update("UPDATE import_jobs SET user_id = ? WHERE user_id = ?", toId, fromId);
        jdbcTemplate.update("UPDATE export_jobs SET user_id = ? WHERE user_id = ?", toId, fromId);

        legacy.setLegacyOwner(false);
        userRepository.save(legacy);

        return Map.of(
                "migratedProblems", problems,
                "migratedSubmissions", submissions,
                "message", "Legacy vault records safely migrated to your account"
        );
    }

    private AuthSession createSession(User user, UUID familyId, String userAgent, String ipAddress) {
        String accessToken = jwtService.generateAccessToken(user);
        byte[] bytes = new byte[48];
        secureRandom.nextBytes(bytes);
        String rawRefreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(JwtService.sha256Hex(rawRefreshToken));
        refreshToken.setFamilyId(familyId);
        refreshToken.setExpiresAt(Instant.now().plusMillis(refreshExpirationMs));
        refreshToken.setUserAgent(userAgent != null ? userAgent.substring(0, Math.min(255, userAgent.length())) : null);
        refreshToken.setIpAddress(ipAddress != null ? ipAddress.substring(0, Math.min(64, ipAddress.length())) : null);
        refreshTokenRepository.save(refreshToken);

        long refreshSeconds = Math.max(1L, refreshExpirationMs / 1000L);
        AuthResponse response = new AuthResponse(accessToken, jwtService.getExpirationSeconds(), toProfile(user));
        return new AuthSession(response, rawRefreshToken, refreshSeconds);
    }

    @Transactional
    public UserProfileResponse updateSettings(User user, UpdateSettingsRequest req) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (req.displayName() != null && !req.displayName().isBlank()) {
            managed.setFullName(req.displayName().trim());
            managed.setDisplayName(req.displayName().trim());
        }
        if (req.preferredAiModel() != null && !req.preferredAiModel().isBlank()) {
            managed.setPreferredAiModel(req.preferredAiModel().trim());
        }
        if (req.geminiApiKey() != null && !req.geminiApiKey().isBlank()) {
            managed.setGeminiApiKey(req.geminiApiKey().trim());
        }
        managed = userRepository.save(managed);
        return toProfile(managed);
    }

    @Transactional
    public ApiTokenResponse generateExtensionToken(User user) {
        User managed = userRepository.findById(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = "dsav_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String prefix = rawToken.substring(0, 12);
        managed.setApiTokenHash(JwtService.sha256Hex(rawToken));
        managed.setApiTokenPrefix(prefix);
        userRepository.save(managed);
        return new ApiTokenResponse(rawToken, prefix);
    }

    public UserProfileResponse toProfile(User user) {
        return new UserProfileResponse(
                user.getId().toString(),
                user.getFullName(),
                user.getUsername(),
                user.getEmail(),
                user.getDisplayName(),
                user.getRole().name(),
                user.getAccountStatus().name(),
                user.getPreferredAiModel(),
                user.getApiTokenPrefix(),
                user.getGeminiApiKey() != null && !user.getGeminiApiKey().isBlank(),
                user.getLastLoginAt() != null ? user.getLastLoginAt().toString() : null
        );
    }
}
