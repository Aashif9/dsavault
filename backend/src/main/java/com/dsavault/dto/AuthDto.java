package com.dsavault.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class AuthDto {

    public record RegisterRequest(
            @NotBlank(message = "Full name is required")
            @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters")
            String fullName,

            @NotBlank(message = "Username is required")
            @Size(min = 3, max = 40, message = "Username must be between 3 and 40 characters")
            @Pattern(regexp = "^[a-zA-Z0-9_.-]+$", message = "Username may only contain letters, numbers, underscores, dots, and hyphens")
            String username,

            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
            String password,

            @NotBlank(message = "Please confirm your password")
            String confirmPassword
    ) {}

    public record LoginRequest(
            @NotBlank(message = "Email or username is required")
            String identifier,

            @NotBlank(message = "Password is required")
            String password
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank(message = "Email is required")
            @Email(message = "Enter a valid email address")
            String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required")
            String token,

            @NotBlank(message = "New password is required")
            @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
            String newPassword,

            @NotBlank(message = "Please confirm your new password")
            String confirmPassword
    ) {}

    public record UserProfileResponse(
            String id,
            String fullName,
            String username,
            String email,
            String displayName,
            String role,
            String accountStatus,
            String preferredAiModel,
            String apiTokenPrefix,
            boolean hasGeminiApiKey,
            String lastLoginAt
    ) {}

    public record AuthResponse(
            String token,
            long expiresInSeconds,
            UserProfileResponse user
    ) {}

    public record UpdateSettingsRequest(
            @Size(min = 2, max = 120) String displayName,
            String preferredAiModel,
            String geminiApiKey
    ) {}

    public record ApiTokenResponse(
            String apiToken,
            String prefix
    ) {}
}
