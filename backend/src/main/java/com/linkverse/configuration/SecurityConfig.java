package com.linkverse.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linkverse.security.SessionFilter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;

import java.time.Instant;
import java.util.*;

@Configuration
public class SecurityConfig {
    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<SessionFilter>
            disableServletRegistration(SessionFilter filter) {
        var registration =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, SessionFilter filter, ObjectMapper json)
            throws Exception {
        return http.csrf(c -> c.disable())
                .cors(c -> {})
                .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        a ->
                                a.dispatcherTypeMatchers(
                                                jakarta.servlet.DispatcherType.ASYNC,
                                                jakarta.servlet.DispatcherType.ERROR)
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/auth/register",
                                                "/api/auth/login")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST, "/api/public/links/*/resolve")
                                        .permitAll()
                                        .requestMatchers(
                                                "/", "/index.html", "/assets/**", "/favicon.svg",
                                                "/link-sculpture.png", "/demo-workspace.json")
                                        .permitAll()
                                        .requestMatchers(
                                                "/r/**",
                                                "/v3/api-docs/**",
                                                "/swagger-ui/**",
                                                "/swagger-ui.html",
                                                "/error",
                                                "/api/health")
                                        .permitAll()
                                        .anyRequest()
                                        .authenticated())
                .exceptionHandling(
                        e ->
                                e.authenticationEntryPoint(
                                                (req, res, ex) -> {
                                                    res.setStatus(401);
                                                    res.setContentType("application/json");
                                                    json.writeValue(
                                                            res.getOutputStream(),
                                                            Map.of(
                                                                    "error",
                                                                    Map.of(
                                                                            "code",
                                                                            "UNAUTHENTICATED",
                                                                            "message",
                                                                            "A valid Bearer session token is required",
                                                                            "details",
                                                                            List.of()),
                                                                    "timestamp",
                                                                    Instant.now().toString(),
                                                                    "path",
                                                                    req.getRequestURI()));
                                                })
                                        .accessDeniedHandler(
                                                (req, res, ex) -> {
                                                    res.setStatus(403);
                                                    res.setContentType("application/json");
                                                    json.writeValue(
                                                            res.getOutputStream(),
                                                            Map.of(
                                                                    "error",
                                                                    Map.of(
                                                                            "code",
                                                                            "FORBIDDEN",
                                                                            "message",
                                                                            "Access denied",
                                                                            "details",
                                                                            List.of()),
                                                                    "timestamp",
                                                                    Instant.now().toString(),
                                                                    "path",
                                                                    req.getRequestURI()));
                                                }))
                .addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${app.cors-origins}") String origins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.asList(origins.split(",")));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Link-Password"));
        config.setExposedHeaders(
                List.of("Location", "X-Cache", "X-Request-Id", "Server-Timing", "Retry-After"));
        config.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
