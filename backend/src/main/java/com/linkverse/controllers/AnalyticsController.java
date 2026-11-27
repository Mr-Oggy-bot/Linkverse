package com.linkverse.controllers;

import com.linkverse.analytics.*;
import com.linkverse.dto.Api.Envelope;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {
    private final AnalyticsService analytics;
    private final TrafficHub traffic;

    public AnalyticsController(AnalyticsService analytics, TrafficHub traffic) {
        this.analytics = analytics;
        this.traffic = traffic;
    }

    @GetMapping("/dashboard")
    public Envelope<AnalyticsService.Dashboard> dashboard(
            @AuthenticationPrincipal UUID owner,
            @RequestParam(defaultValue = "real") String dataset) {
        return Envelope.of(analytics.dashboard(owner, null, dataset));
    }

    @GetMapping("/links/{id}")
    public Envelope<AnalyticsService.Dashboard> link(
            @AuthenticationPrincipal UUID owner,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "real") String dataset) {
        return Envelope.of(analytics.dashboard(owner, id, dataset));
    }

    @GetMapping(value = "/live", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter live(@AuthenticationPrincipal UUID owner) {
        return traffic.subscribe(owner);
    }
}
