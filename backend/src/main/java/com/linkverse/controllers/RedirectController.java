package com.linkverse.controllers;

import com.linkverse.caching.RateLimiter;
import com.linkverse.dto.Api.*;
import com.linkverse.services.ResolutionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@SecurityRequirements
public class RedirectController {
    private final ResolutionService resolution;
    private final RateLimiter rate;

    public RedirectController(ResolutionService resolution, RateLimiter rate) {
        this.resolution = resolution;
        this.rate = rate;
    }

    @GetMapping("/r/{code}")
    @Operation(summary = "Resolve and issue HTTP 302; use X-Link-Password for protected links")
    public ResponseEntity<Void> redirect(
            @PathVariable String code,
            @RequestHeader(value = "X-Link-Password", required = false) String password,
            HttpServletRequest request) {
        return response(resolve(code, password, request));
    }

    @PostMapping("/r/{code}")
    @Operation(summary = "Resolve a protected link using a JSON password body and issue HTTP 302")
    public ResponseEntity<Void> protectedRedirect(
            @PathVariable String code,
            @Valid @RequestBody Password input,
            HttpServletRequest request) {
        return response(resolve(code, input.password(), request));
    }

    @PostMapping("/api/public/links/{code}/resolve")
    @Operation(
            summary =
                    "Resolve to JSON for Swagger/password forms; records a real click and consumes one-time links")
    public Envelope<Resolved> resolveJson(
            @PathVariable String code,
            @Valid @RequestBody(required = false) Password input,
            HttpServletRequest request) {
        return Envelope.of(resolve(code, input == null ? null : input.password(), request));
    }

    private Resolved resolve(String code, String password, HttpServletRequest request) {
        rate.check("redirect:" + request.getRemoteAddr());
        return resolution.resolve(
                code, password, request.getHeader("User-Agent"), request.getHeader("Referer"));
    }

    private ResponseEntity<Void> response(Resolved resolved) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(resolved.destination()))
                .header("X-Cache", resolved.cacheHit() ? "HIT" : "MISS")
                .header(
                        "Server-Timing",
                        "resolution;dur=" + (resolved.serverLatencyNanos() / 1000000.0))
                .cacheControl(CacheControl.noStore())
                .build();
    }
}
