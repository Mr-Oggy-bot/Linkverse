package com.linkverse.controllers;

import com.linkverse.analytics.TrafficHub;
import com.linkverse.benchmarking.BenchmarkService;
import com.linkverse.caching.LinkCache;
import com.linkverse.dto.Api.*;
import com.linkverse.services.DemoService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class OperationsController {
    private final LinkCache cache;
    private final TrafficHub traffic;
    private final BenchmarkService benchmarks;
    private final DemoService demo;
    private final JdbcTemplate jdbc;

    public OperationsController(
            LinkCache cache,
            TrafficHub traffic,
            BenchmarkService benchmarks,
            DemoService demo,
            JdbcTemplate jdbc) {
        this.cache = cache;
        this.traffic = traffic;
        this.benchmarks = benchmarks;
        this.demo = demo;
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    @SecurityRequirements
    public Envelope<Map<String, String>> health() {
        jdbc.queryForObject("select 1", Integer.class);
        return Envelope.of(
                Map.of(
                        "status",
                        "UP",
                        "database",
                        "UP",
                        "redis",
                        cache.healthy() ? "UP" : "DEGRADED"));
    }

    @GetMapping("/cache/stats")
    public Envelope<LinkCache.Stats> stats() {
        return Envelope.of(cache.stats());
    }

    @GetMapping("/cache/traces")
    public Envelope<List<TrafficHub.Traffic>> traces(@AuthenticationPrincipal UUID owner) {
        return Envelope.of(traffic.traces(owner));
    }

    @PostMapping("/benchmarks")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Start one bounded real benchmark; poll the returned id")
    public Envelope<BenchmarkService.RunView> benchmark(
            @AuthenticationPrincipal UUID owner, @Valid @RequestBody BenchmarkInput input) {
        return Envelope.of(benchmarks.start(owner, input));
    }

    @GetMapping("/benchmarks")
    public Envelope<List<BenchmarkService.RunView>> list(@AuthenticationPrincipal UUID owner) {
        return Envelope.of(benchmarks.list(owner));
    }

    @GetMapping("/benchmarks/{id}")
    public Envelope<BenchmarkService.RunView> result(
            @AuthenticationPrincipal UUID owner, @PathVariable UUID id) {
        return Envelope.of(benchmarks.get(owner, id));
    }

    @PostMapping("/demo/seed")
    @Operation(
            summary =
                    "Idempotently create six labeled demo links and 780 synthetic clicks for the current user")
    public Envelope<DemoResult> seed(@AuthenticationPrincipal UUID owner) {
        return Envelope.of(demo.seed(owner));
    }
}
