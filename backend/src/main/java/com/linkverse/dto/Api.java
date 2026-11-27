package com.linkverse.dto;

import com.linkverse.entities.*;
import com.linkverse.strategies.Algorithm;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.*;

/** Immutable frontend contracts; entities and credential hashes never cross the HTTP boundary. */
public final class Api {
    private Api() {}

    public record Envelope<T>(T data, Meta meta) {
        public static <T> Envelope<T> of(T data) {
            return new Envelope<>(data, new Meta(Instant.now()));
        }
    }

    public record Meta(Instant timestamp) {}

    public record Register(
            @NotBlank @Email @Size(max = 254) @Schema(example = "student@example.com") String email,
            @NotBlank @Size(min = 10, max = 72) @Schema(example = "LocalDemo!2026") String password,
            @NotBlank @Size(max = 80) @Schema(example = "Student") String displayName) {}

    public record Login(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {}

    public record Profile(
            UUID id, String email, String displayName, String timezone, Instant createdAt) {
        public static Profile from(AppUser u) {
            return new Profile(
                    u.getId(), u.getEmail(), u.getDisplayName(), u.getTimezone(), u.getCreatedAt());
        }
    }

    public record ProfileUpdate(
            @NotBlank @Size(max = 80) String displayName,
            @NotBlank @Size(max = 60) String timezone) {}

    public record Auth(String accessToken, String tokenType, Instant expiresAt, Profile user) {}

    @Schema(
            description =
                    "PUT replaces all mutable fields. Alias and algorithm are immutable after creation. Null password removes protection.")
    public record LinkInput(
            @NotBlank @Size(max = 2048) @Schema(example = "https://example.com/course")
                    String targetUrl,
            @Size(max = 120) String title,
            @Size(max = 60) String category,
            @Pattern(regexp = "[A-Za-z0-9_-]{3,40}") @Schema(example = "my-course") String alias,
            Algorithm algorithm,
            @Size(max = 2048) String androidUrl,
            @Size(max = 2048) String iosUrl,
            @Size(min = 4, max = 72) String password,
            Boolean active,
            Boolean oneTime,
            Instant expiresAt,
            @Size(max = 10) Set<@NotBlank @Size(max = 40) String> tags) {}

    public record LinkView(
            UUID id,
            String code,
            String shortUrl,
            String targetUrl,
            String title,
            String category,
            String androidUrl,
            String iosUrl,
            boolean passwordProtected,
            boolean active,
            boolean oneTime,
            Instant consumedAt,
            Instant expiresAt,
            Set<String> tags,
            String algorithm,
            boolean synthetic,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        public static LinkView from(Link l, String base) {
            return new LinkView(
                    l.getId(),
                    l.getCode(),
                    base + "/r/" + l.getCode(),
                    l.getTargetUrl(),
                    l.getTitle(),
                    l.getCategory(),
                    l.getAndroidUrl(),
                    l.getIosUrl(),
                    l.getPasswordHash() != null,
                    l.isActive(),
                    l.isOneTime(),
                    l.getConsumedAt(),
                    l.getExpiresAt(),
                    Set.copyOf(l.getTags()),
                    l.getAlgorithm(),
                    l.isSynthetic(),
                    l.getCreatedAt(),
                    l.getUpdatedAt(),
                    l.getVersion());
        }
    }

    public record PageView<T>(
            List<T> items, int page, int size, long totalElements, int totalPages) {}

    public record Password(@NotBlank @Size(max = 72) String password) {}

    public record Resolved(
            String destination,
            String code,
            boolean cacheHit,
            List<String> stages,
            long serverLatencyNanos) {}

    public record BenchmarkInput(
            @NotNull UUID linkId,
            @Min(20) @Max(2000) int iterations,
            @Min(1) @Max(8) int concurrency) {}

    public record DemoResult(boolean synthetic, int links, int clicks) {}
}
