package com.linkverse.caching;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linkverse.entities.Link;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.*;

@Component
public class LinkCache {
    public record Destination(long version, String targetUrl, String androidUrl, String iosUrl) {
        public static Destination from(Link l) {
            return new Destination(
                    l.getVersion(), l.getTargetUrl(), l.getAndroidUrl(), l.getIosUrl());
        }
    }

    public record Stats(
            boolean available,
            long hits,
            long misses,
            long failures,
            long invalidations,
            double hitRatio,
            int ttlSeconds,
            String scope,
            String counterSemantics) {}

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final int ttl;
    private final LongAdder hits = new LongAdder(),
            misses = new LongAdder(),
            failures = new LongAdder(),
            invalidations = new LongAdder();
    private final AtomicLong retryAfter = new AtomicLong();

    public LinkCache(
            StringRedisTemplate redis,
            ObjectMapper json,
            @Value("${app.cache-ttl-seconds}") int ttl) {
        this.redis = redis;
        this.json = json;
        this.ttl = ttl;
    }

    private boolean allowed() {
        return System.currentTimeMillis() >= retryAfter.get();
    }

    private void failed() {
        failures.increment();
        retryAfter.set(System.currentTimeMillis() + 3000);
    }

    public Optional<Destination> get(String code, long version) {
        if (allowed())
            try {
                String value = redis.opsForValue().get("lv:destination:" + code);
                if (value != null) {
                    Destination d = json.readValue(value, Destination.class);
                    if (d.version() == version) {
                        hits.increment();
                        return Optional.of(d);
                    }
                }
            } catch (Exception e) {
                failed();
            }
        misses.increment();
        return Optional.empty();
    }

    public void put(String code, Destination destination, Instant expiry) {
        if (!allowed()) return;
        long seconds =
                expiry == null
                        ? ttl
                        : Math.min(ttl, Duration.between(Instant.now(), expiry).getSeconds());
        if (seconds <= 0) return;
        try {
            redis.opsForValue()
                    .set(
                            "lv:destination:" + code,
                            json.writeValueAsString(destination),
                            Duration.ofSeconds(seconds));
        } catch (Exception e) {
            failed();
        }
    }

    public void invalidate(String code) {
        invalidations.increment();
        if (!allowed()) return;
        try {
            redis.delete("lv:destination:" + code);
        } catch (Exception e) {
            failed();
        }
    }

    public void incrementClicks(UUID id) {
        if (!allowed()) return;
        try {
            redis.execute(
                    new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                            "local n=redis.call('INCR',KEYS[1]); redis.call('EXPIRE',KEYS[1],2592000); return n",
                            Long.class),
                    List.of("lv:clicks:" + id));
        } catch (Exception e) {
            failed();
        }
    }

    public boolean healthy() {
        if (!allowed()) return false;
        try (var connection =
                Objects.requireNonNull(redis.getConnectionFactory()).getConnection()) {
            return "PONG".equals(connection.ping());
        } catch (Exception e) {
            failed();
            return false;
        }
    }

    public Stats stats() {
        long h = hits.sum(), m = misses.sum();
        return new Stats(
                healthy(),
                h,
                m,
                failures.sum(),
                invalidations.sum(),
                h + m == 0 ? 0 : (double) h / (h + m),
                ttl,
                "This backend process since startup",
                "Redis click counters are best effort; PostgreSQL analytics are authoritative");
    }
}
