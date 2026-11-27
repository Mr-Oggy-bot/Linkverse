package com.linkverse.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "benchmark_runs")
public class BenchmarkRun {
    @Id private UUID id = UUID.randomUUID();

    @Column(nullable = false)
    private UUID ownerId;

    @Column(nullable = false, length = 20)
    private String status = "QUEUED";

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant completedAt;

    @Column(columnDefinition = "text")
    private String resultJson;

    @Column(length = 255)
    private String error;

    protected BenchmarkRun() {}

    public BenchmarkRun(UUID owner) {
        ownerId = owner;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public String getResultJson() {
        return resultJson;
    }

    public String getError() {
        return error;
    }

    public void running() {
        status = "RUNNING";
    }

    public void complete(String result) {
        status = "COMPLETED";
        resultJson = result;
        completedAt = Instant.now();
    }

    public void fail() {
        status = "FAILED";
        error = "Benchmark could not complete; check server logs.";
        completedAt = Instant.now();
    }
}
