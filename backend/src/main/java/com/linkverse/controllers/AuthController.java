package com.linkverse.controllers;

import com.linkverse.caching.RateLimiter;
import com.linkverse.dto.Api.*;
import com.linkverse.services.AuthService;

import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final AuthService auth;
    private final RateLimiter rate;

    public AuthController(AuthService auth, RateLimiter rate) {
        this.auth = auth;
        this.rate = rate;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    @Operation(summary = "Register and receive a revocable Bearer session")
    public Envelope<Auth> register(@Valid @RequestBody Register input, HttpServletRequest request) {
        rate.check("auth:" + request.getRemoteAddr());
        return Envelope.of(auth.register(input));
    }

    @PostMapping("/auth/login")
    @SecurityRequirements
    public Envelope<Auth> login(@Valid @RequestBody Login input, HttpServletRequest request) {
        rate.check("auth:" + request.getRemoteAddr());
        return Envelope.of(auth.login(input));
    }

    @PostMapping("/auth/logout")
    public Envelope<Map<String, Boolean>> logout(
            @RequestHeader("Authorization") String authorization) {
        auth.logout(authorization);
        return Envelope.of(Map.of("loggedOut", true));
    }

    @GetMapping("/users/me")
    public Envelope<Profile> profile(@AuthenticationPrincipal UUID owner) {
        return Envelope.of(auth.profile(owner));
    }

    @PutMapping("/users/me")
    public Envelope<Profile> update(
            @AuthenticationPrincipal UUID owner, @Valid @RequestBody ProfileUpdate input) {
        return Envelope.of(auth.update(owner, input));
    }
}
