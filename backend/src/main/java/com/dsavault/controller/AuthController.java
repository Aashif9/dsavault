package com.dsavault.controller;

import com.dsavault.domain.entity.User;
import com.dsavault.dto.AuthDto.*;
import com.dsavault.security.CookieService;
import com.dsavault.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final UserService userService;
    private final CookieService cookieService;
    private final boolean authEnabled;

    public AuthController(
            UserService userService,
            CookieService cookieService,
            @Value("${app.auth.enabled:true}") boolean authEnabled) {
        this.userService = userService;
        this.cookieService = cookieService;
        this.authEnabled = authEnabled;
    }

    @GetMapping("/auth/mode")
    public ResponseEntity<Map<String, Boolean>> authMode() {
        return ResponseEntity.ok(Map.of("authEnabled", authEnabled));
    }

    @PostMapping("/auth/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        UserService.AuthSession session = userService.register(
                request,
                httpRequest.getHeader("User-Agent"),
                extractClientIp(httpRequest)
        );
        cookieService.setAuthCookies(
                httpResponse,
                session.response().token(),
                session.response().expiresInSeconds(),
                session.rawRefreshToken(),
                session.refreshExpirationSeconds()
        );
        return ResponseEntity.ok(session.response());
    }

    @PostMapping("/auth/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        UserService.AuthSession session = userService.login(
                request,
                httpRequest.getHeader("User-Agent"),
                extractClientIp(httpRequest)
        );
        cookieService.setAuthCookies(
                httpResponse,
                session.response().token(),
                session.response().expiresInSeconds(),
                session.rawRefreshToken(),
                session.refreshExpirationSeconds()
        );
        return ResponseEntity.ok(session.response());
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<AuthResponse> refresh(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            @RequestBody(required = false) Map<String, String> body) {
        String rawRefresh = cookieService.extractCookie(httpRequest, CookieService.REFRESH_COOKIE)
                .orElseGet(() -> body != null ? body.get("refreshToken") : null);
        UserService.AuthSession session = userService.refresh(
                rawRefresh,
                httpRequest.getHeader("User-Agent"),
                extractClientIp(httpRequest)
        );
        cookieService.setAuthCookies(
                httpResponse,
                session.response().token(),
                session.response().expiresInSeconds(),
                session.rawRefreshToken(),
                session.refreshExpirationSeconds()
        );
        return ResponseEntity.ok(session.response());
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Map<String, String>> logout(
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            @RequestBody(required = false) Map<String, String> body) {
        String rawRefresh = cookieService.extractCookie(httpRequest, CookieService.REFRESH_COOKIE)
                .orElseGet(() -> body != null ? body.get("refreshToken") : null);
        userService.logout(rawRefresh);
        cookieService.clearAuthCookies(httpResponse);
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

    @PostMapping("/auth/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(userService.forgotPassword(request));
    }

    @PostMapping("/auth/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        userService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully. Please sign in."));
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> me(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(userService.toProfile(user));
    }

    @PatchMapping("/me/settings")
    public ResponseEntity<UserProfileResponse> updateSettings(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody UpdateSettingsRequest request) {
        return ResponseEntity.ok(userService.updateSettings(user, request));
    }

    @PostMapping("/me/extension-token")
    public ResponseEntity<ApiTokenResponse> generateExtensionToken(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(userService.generateExtensionToken(user));
    }

    @PostMapping("/me/claim-legacy-vault")
    public ResponseEntity<Map<String, Object>> claimLegacyVault(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(userService.claimLegacyVault(user));
    }

    @GetMapping("/me/ai-models")
    public ResponseEntity<Map<String, List<String>>> getSupportedAiModels() {
        return ResponseEntity.ok(Map.of("models", UserService.SUPPORTED_AI_MODELS));
    }

    private String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
