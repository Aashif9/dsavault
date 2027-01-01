package com.dsavault.security;

import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.AccountStatus;
import com.dsavault.repository.UserRepository;
import com.dsavault.service.UserService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CookieService cookieService;
    private final UserRepository userRepository;
    private final UserService userService;
    private final boolean authEnabled;
    private final List<String> allowedOrigins;

    public JwtAuthFilter(
            JwtService jwtService,
            CookieService cookieService,
            UserRepository userRepository,
            UserService userService,
            @Value("${app.auth.enabled:true}") boolean authEnabled,
            @Value("${app.cors.allowed-origins:http://localhost:3000}") String allowedOrigins) {
        this.jwtService = jwtService;
        this.cookieService = cookieService;
        this.userRepository = userRepository;
        this.userService = userService;
        this.authEnabled = authEnabled;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            boolean usedCookieAuth = false;
            Optional<User> resolvedOpt = resolveFromBearer(request);

            if (resolvedOpt.isEmpty()) {
                resolvedOpt = resolveFromCookie(request);
                usedCookieAuth = resolvedOpt.isPresent();
            }

            if (resolvedOpt.isEmpty()) {
                resolvedOpt = resolveFromVaultToken(request);
            }

            // CSRF Origin check for cookie-authenticated mutating requests
            if (authEnabled && usedCookieAuth && isMutating(request.getMethod())) {
                String origin = request.getHeader("Origin");
                if (origin != null && !origin.isBlank() && !isAllowedOrigin(origin)) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "CSRF origin rejected");
                    return;
                }
            }

            User resolvedUser = resolvedOpt
                    .filter(u -> u.getAccountStatus() == AccountStatus.ACTIVE)
                    .orElseGet(() -> authEnabled ? null : userService.getOrCreateDefaultLocalUser());

            if (resolvedUser != null) {
                var auth = new UsernamePasswordAuthenticationToken(
                        resolvedUser,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + resolvedUser.getRole().name()))
                );
                auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isMutating(String method) {
        return HttpMethod.POST.matches(method)
                || HttpMethod.PUT.matches(method)
                || HttpMethod.PATCH.matches(method)
                || HttpMethod.DELETE.matches(method);
    }

    private boolean isAllowedOrigin(String origin) {
        return allowedOrigins.isEmpty() || allowedOrigins.stream().anyMatch(origin::equalsIgnoreCase);
    }

    private Optional<User> resolveFromBearer(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return Optional.empty();
        }
        String token = header.substring(7).trim();
        if (!jwtService.isValid(token)) {
            return Optional.empty();
        }
        UUID userId = jwtService.extractUserId(token);
        return userRepository.findById(userId);
    }

    private Optional<User> resolveFromCookie(HttpServletRequest request) {
        return cookieService.extractCookie(request, CookieService.ACCESS_COOKIE)
                .filter(jwtService::isValid)
                .map(jwtService::extractUserId)
                .flatMap(userRepository::findById);
    }

    private Optional<User> resolveFromVaultToken(HttpServletRequest request) {
        String vaultToken = request.getHeader("X-Vault-Token");
        if (vaultToken == null || vaultToken.isBlank()) {
            return Optional.empty();
        }
        String hash = JwtService.sha256Hex(vaultToken.trim());
        return userRepository.findByApiTokenHash(hash);
    }
}
