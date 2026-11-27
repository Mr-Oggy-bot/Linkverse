package com.linkverse.entities;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "links")
public class Link {
    @Id private UUID id = UUID.randomUUID();

    @Column(nullable = false)
    private UUID ownerId;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 2048)
    private String targetUrl;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 60)
    private String category;

    @Column(length = 2048)
    private String androidUrl;

    @Column(length = 2048)
    private String iosUrl;

    @Column(length = 100)
    private String passwordHash;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private boolean oneTime;

    private Instant consumedAt;
    private Instant expiresAt;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(nullable = false, length = 20)
    private String algorithm;

    @Column(nullable = false)
    private boolean synthetic;

    @Version private long version;

    @ElementCollection
    @CollectionTable(name = "link_tags", joinColumns = @JoinColumn(name = "link_id"))
    @Column(name = "tag", length = 40)
    private Set<String> tags = new HashSet<>();

    protected Link() {}

    public Link(UUID ownerId, String code, String algorithm) {
        this.ownerId = ownerId;
        this.code = code;
        this.algorithm = algorithm;
    }

    public void configure(
            String target,
            String title,
            String category,
            String android,
            String ios,
            String password,
            boolean active,
            boolean oneTime,
            Instant expiry,
            Set<String> tags) {
        this.targetUrl = target;
        this.title = title;
        this.category = category;
        this.androidUrl = android;
        this.iosUrl = ios;
        this.passwordHash = password;
        this.active = active;
        this.oneTime = oneTime;
        this.expiresAt = expiry;
        this.tags.clear();
        this.tags.addAll(tags);
        this.updatedAt = Instant.now();
    }

    public void consume() {
        consumedAt = Instant.now();
        updatedAt = consumedAt;
    }

    public void markSynthetic() {
        synthetic = true;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getCode() {
        return code;
    }

    public String getTargetUrl() {
        return targetUrl;
    }

    public String getTitle() {
        return title;
    }

    public String getCategory() {
        return category;
    }

    public String getAndroidUrl() {
        return androidUrl;
    }

    public String getIosUrl() {
        return iosUrl;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isOneTime() {
        return oneTime;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getAlgorithm() {
        return algorithm;
    }

    public boolean isSynthetic() {
        return synthetic;
    }

    public long getVersion() {
        return version;
    }

    public Set<String> getTags() {
        return Collections.unmodifiableSet(tags);
    }
}
