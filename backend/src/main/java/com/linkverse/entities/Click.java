package com.linkverse.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "clicks")
public class Click {
    @Id private UUID id = UUID.randomUUID();

    @Column(nullable = false)
    private UUID linkId;

    @Column(nullable = false)
    private Instant clickedAt;

    @Column(nullable = false, length = 20)
    private String device;

    @Column(nullable = false, length = 30)
    private String browser;

    @Column(nullable = false, length = 255)
    private String referrer;

    @Column(nullable = false, length = 80)
    private String country;

    @Column(nullable = false)
    private long latencyNanos;

    @Column(nullable = false)
    private boolean cacheHit;

    @Column(nullable = false)
    private boolean synthetic;

    protected Click() {}

    public Click(
            UUID linkId,
            Instant at,
            String device,
            String browser,
            String referrer,
            String country,
            long nanos,
            boolean hit,
            boolean synthetic) {
        this.linkId = linkId;
        this.clickedAt = at;
        this.device = device;
        this.browser = browser;
        this.referrer = referrer;
        this.country = country;
        this.latencyNanos = nanos;
        this.cacheHit = hit;
        this.synthetic = synthetic;
    }

    public Instant getClickedAt() {
        return clickedAt;
    }

    public String getDevice() {
        return device;
    }

    public String getBrowser() {
        return browser;
    }

    public String getReferrer() {
        return referrer;
    }

    public String getCountry() {
        return country;
    }

    public long getLatencyNanos() {
        return latencyNanos;
    }

    public boolean isCacheHit() {
        return cacheHit;
    }

    public boolean isSynthetic() {
        return synthetic;
    }
}
