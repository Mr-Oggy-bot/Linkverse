package com.linkverse.caching;

import com.linkverse.exceptions.ApiException;
import com.linkverse.utilities.Hashes;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RateLimiter {
    private record Window(long minute, AtomicLong count) {}

    private final ConcurrentHashMap<String, Window> local = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final int limit;
    private volatile long retryAfter;
    private static final DefaultRedisScript<Long> SCRIPT =
            new DefaultRedisScript<>(
                    "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],65) end; return n",
                    Long.class);

    public RateLimiter(StringRedisTemplate redis, @Value("${app.rate-limit}") int limit) {
        this.redis = redis;
        this.limit = limit;
    }

    public void check(String identity) {
        long now = System.currentTimeMillis(), minute = now / 60000;
        String key = Hashes.sha256(identity) + ":" + minute;
        // Count locally even when Redis is up so an outage cannot reset this instance's budget.
        if (local.size() > 10000) local.entrySet().removeIf(e -> e.getValue().minute() < minute);
        if (local.size() > 10000 && !local.containsKey(key)) throw limited();
        long localCount =
                local.computeIfAbsent(key, k -> new Window(minute, new AtomicLong()))
                        .count()
                        .incrementAndGet();
        long count = localCount;
        if (now >= retryAfter)
            try {
                Long result = redis.execute(SCRIPT, List.of("lv:rate:" + key));
                if (result != null) count = Math.max(count, result);
            } catch (Exception e) {
                retryAfter = now + 3000;
            }
        if (count > limit) throw limited();
    }

    private ApiException limited() {
        return new ApiException(
                HttpStatus.TOO_MANY_REQUESTS,
                "RATE_LIMITED",
                "Too many requests; retry in the next minute");
    }
}
