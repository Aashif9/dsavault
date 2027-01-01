package com.dsavault.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final String allowedOrigins;
    private final boolean authEnabled;

    public SecurityConfig(
            JwtAuthFilter jwtAuthFilter,
            @Value("${app.cors.allowed-origins}") String allowedOrigins,
            @Value("${app.auth.enabled:true}") boolean authEnabled) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.allowedOrigins = allowedOrigins;
        this.authEnabled = authEnabled;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Authentication required\"}");
                        })
                        .accessDeniedHandler((req, res, deniedEx) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write("{\"status\":403,\"error\":\"Forbidden\",\"message\":\"Access denied\"}");
                        })
                )
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    if (authEnabled) {
                        auth.requestMatchers("/", "/api/v1/auth/**", "/actuator/health").permitAll()
                                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                                .anyRequest().authenticated();
                    } else {
                        auth.anyRequest().permitAll();
                    }
                })
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        CorsConfiguration appConfig = new CorsConfiguration();
        appConfig.setAllowedOriginPatterns(origins.isEmpty() ? List.of("*") : origins);
        appConfig.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        appConfig.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Vault-Token"));
        appConfig.setExposedHeaders(List.of("Content-Disposition"));
        appConfig.setAllowCredentials(true);

        // Allow direct browser Bookmarklet sync from https://leetcode.com to extension/bookmarklet endpoints
        CorsConfiguration bookmarkletConfig = new CorsConfiguration();
        List<String> bmOrigins = new java.util.ArrayList<>(origins);
        bmOrigins.add("https://leetcode.com");
        bookmarkletConfig.setAllowedOriginPatterns(bmOrigins);
        bookmarkletConfig.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        bookmarkletConfig.setAllowedHeaders(List.of("Content-Type", "X-Vault-Token"));
        bookmarkletConfig.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/import/extension-problems", bookmarkletConfig);
        source.registerCorsConfiguration("/api/v1/import/extension-batch", bookmarkletConfig);
        source.registerCorsConfiguration("/api/v1/import/latest-submission", bookmarkletConfig);
        source.registerCorsConfiguration("/api/v1/import/existing-submission-ids", bookmarkletConfig);
        source.registerCorsConfiguration("/**", appConfig);
        return source;
    }
}
