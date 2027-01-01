package com.dsavault;

import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.Role;
import com.dsavault.dto.AuthDto.LoginRequest;
import com.dsavault.dto.AuthDto.RegisterRequest;
import com.dsavault.repository.UserRepository;
import com.dsavault.security.CookieService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.auth.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompleteAuthFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    @Test
    void registrationValidationDuplicatesAndRoleEnforcement() throws Exception {
        // Injecting role=ADMIN in JSON must be ignored; user must always be USER
        String payloadWithRole = """
                {
                  "fullName": "Alice Coder",
                  "username": "alice_coder",
                  "email": "alice@dsavault.dev",
                  "password": "StrongPassword1!",
                  "confirmPassword": "StrongPassword1!",
                  "role": "ADMIN"
                }
                """;
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadWithRole))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(jsonPath("$.user.username").value("alice_coder"));

        // Duplicate email rejected
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Alice Two", "alice_two", "alice@dsavault.dev", "StrongPassword1!", "StrongPassword1!"))))
                .andExpect(status().isConflict());

        // Duplicate username rejected (case-insensitive)
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Alice Three", "ALICE_CODER", "alice3@dsavault.dev", "StrongPassword1!", "StrongPassword1!"))))
                .andExpect(status().isConflict());

        // Mismatched confirmPassword rejected
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Bob", "bob_coder", "bob@dsavault.dev", "StrongPassword1!", "DifferentPass1!"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginByEmailAndUsernameCookieRotationLogoutAndRateLimit() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Charlie Dev", "charlie_dev", "charlie@dsavault.dev", "SecretPass123!", "SecretPass123!"))))
                .andExpect(status().isOk());

        // Login with username + set HttpOnly cookies
        MvcResult loginByUsername = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("charlie_dev", "SecretPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value("charlie@dsavault.dev"))
                .andReturn();

        Cookie accessCookie = loginByUsername.getResponse().getCookie(CookieService.ACCESS_COOKIE);
        Cookie refreshCookie = loginByUsername.getResponse().getCookie(CookieService.REFRESH_COOKIE);
        assertThat(accessCookie).isNotNull();
        assertThat(accessCookie.isHttpOnly()).isTrue();
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();

        // Access protected endpoint using HttpOnly cookie
        mockMvc.perform(get("/api/v1/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("charlie_dev"));

        // Refresh token rotation
        MvcResult rotated = mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie nextRefreshCookie = rotated.getResponse().getCookie(CookieService.REFRESH_COOKIE);
        assertThat(nextRefreshCookie).isNotNull();
        assertThat(nextRefreshCookie.getValue()).isNotEqualTo(refreshCookie.getValue());

        // Reusing old refresh token must fail AND revoke the family
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(nextRefreshCookie))
                .andExpect(status().isUnauthorized());

        // Login with email and then logout
        MvcResult loginByEmail = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("charlie@dsavault.dev", "SecretPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie emailRefresh = loginByEmail.getResponse().getCookie(CookieService.REFRESH_COOKIE);

        mockMvc.perform(post("/api/v1/auth/logout").cookie(emailRefresh))
                .andExpect(status().isOk());

        // Refresh after logout must fail
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(emailRefresh))
                .andExpect(status().isUnauthorized());

        // Invalid password + rate limiting after 5 failures
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new LoginRequest("charlie_dev", "WrongPassword!"))))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("charlie_dev", "WrongPassword!"))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void adminAuthorizationAndPasswordResetFlow() throws Exception {
        // Register normal user
        MvcResult userReg = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest("Normal User", "normal_user", "normal@dsavault.dev", "Password123!", "Password123!"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie userAccess = userReg.getResponse().getCookie(CookieService.ACCESS_COOKIE);

        // Normal user cannot access /api/v1/admin/users
        mockMvc.perform(get("/api/v1/admin/users").cookie(userAccess))
                .andExpect(status().isForbidden());

        // Promote to ADMIN in DB and verify access
        User admin = userRepository.findByEmailIgnoreCase("normal@dsavault.dev").orElseThrow();
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);

        MvcResult adminLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("normal_user", "Password123!"))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie adminAccess = adminLogin.getResponse().getCookie(CookieService.ACCESS_COOKIE);

        mockMvc.perform(get("/api/v1/admin/users").cookie(adminAccess))
                .andExpect(status().isOk());

        // Forgot & Reset Password
        MvcResult forgot = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"normal@dsavault.dev\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String resetToken = objectMapper.readTree(forgot.getResponse().getContentAsString()).path("resetToken").asText();
        assertThat(resetToken).isNotBlank();

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + resetToken + "\",\"newPassword\":\"NewSecretPass1!\",\"confirmPassword\":\"NewSecretPass1!\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("normal_user", "NewSecretPass1!"))))
                .andExpect(status().isOk());
    }
}
