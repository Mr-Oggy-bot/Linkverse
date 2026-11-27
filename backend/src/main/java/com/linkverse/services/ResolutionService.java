package com.linkverse.services;

import com.linkverse.analytics.TrafficHub;
import com.linkverse.caching.*;
import com.linkverse.dto.Api.Resolved;
import com.linkverse.entities.*;
import com.linkverse.exceptions.ApiException;
import com.linkverse.repositories.*;
import com.linkverse.utilities.Urls;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class ResolutionService {
    private final LinkRepository links;
    private final ClickRepository clicks;
    private final LinkCache cache;
    private final PasswordEncoder passwords;
    private final ApplicationEventPublisher events;

    public ResolutionService(
            LinkRepository links,
            ClickRepository clicks,
            LinkCache cache,
            PasswordEncoder passwords,
            ApplicationEventPublisher events) {
        this.links = links;
        this.clicks = clicks;
        this.cache = cache;
        this.passwords = passwords;
        this.events = events;
    }

    @Transactional
    public Resolved resolve(String code, String password, String userAgent, String referrer) {
        long start = System.nanoTime();
        if (!code.matches("[A-Za-z0-9_-]{1,40}")) throw ApiException.missing();
        var gate = links.lockGate(code).orElseThrow(ApiException::missing);
        Instant now = Instant.now();
        if (!gate.getActive())
            throw new ApiException(HttpStatus.GONE, "LINK_INACTIVE", "Link is inactive");
        if (gate.getExpiresAt() != null && !gate.getExpiresAt().isAfter(now))
            throw new ApiException(HttpStatus.GONE, "LINK_EXPIRED", "Link has expired");
        if (gate.getConsumedAt() != null)
            throw new ApiException(
                    HttpStatus.GONE, "LINK_CONSUMED", "One-time link was already used");
        if (gate.getPasswordHash() != null
                && (password == null
                        || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                        || !passwords.matches(password, gate.getPasswordHash())))
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "LINK_PASSWORD_REQUIRED",
                    "Valid link password is required in X-Link-Password or POST body");
        Optional<LinkCache.Destination> cached = cache.get(code, gate.getVersion());
        boolean hit = cached.isPresent();
        LinkCache.Destination destination =
                cached.orElseGet(
                        () -> {
                            var d =
                                    LinkCache.Destination.from(
                                            links.findById(gate.getId())
                                                    .orElseThrow(ApiException::missing));
                            cache.put(code, d, gate.getExpiresAt());
                            return d;
                        });
        String ua = userAgent == null ? "" : userAgent.toLowerCase(Locale.ROOT);
        String device =
                ua.contains("ipad") || ua.contains("tablet")
                        ? "tablet"
                        : ua.contains("mobile") || ua.contains("android") || ua.contains("iphone")
                                ? "mobile"
                                : "desktop";
        String browser =
                ua.contains("edg/")
                        ? "Edge"
                        : ua.contains("firefox/")
                                ? "Firefox"
                                : ua.contains("chrome/") || ua.contains("crios/")
                                        ? "Chrome"
                                        : ua.contains("safari/") ? "Safari" : "Other";
        String target = destination.targetUrl();
        if (ua.contains("android") && destination.androidUrl() != null)
            target = destination.androidUrl();
        else if ((ua.contains("iphone") || ua.contains("ipad")) && destination.iosUrl() != null)
            target = destination.iosUrl();
        if (gate.getOneTime()) {
            links.findById(gate.getId()).orElseThrow(ApiException::missing).consume();
            events.publishEvent(new TrafficHub.Changed(code));
        }
        List<String> stages =
                List.of(
                        "Spring Boot API",
                        "PostgreSQL access guard",
                        hit ? "Redis HIT" : "Redis MISS / unavailable",
                        "PostgreSQL click persistence",
                        "HTTP redirect");
        long nanos = System.nanoTime() - start;
        // No raw IP, full referrer, user-agent, or untrusted geographic header is stored.
        clicks.save(
                new Click(
                        gate.getId(),
                        now,
                        device,
                        browser,
                        Urls.referrer(referrer),
                        "Unknown",
                        nanos,
                        hit,
                        false));
        events.publishEvent(
                new TrafficHub.Traffic(
                        gate.getOwnerId(),
                        gate.getId(),
                        code,
                        device,
                        browser,
                        "Unknown",
                        hit,
                        nanos,
                        now,
                        false,
                        stages));
        return new Resolved(target, code, hit, stages, nanos);
    }
}
