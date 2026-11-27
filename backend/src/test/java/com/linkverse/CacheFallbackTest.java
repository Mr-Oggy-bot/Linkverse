package com.linkverse;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linkverse.caching.*;
import com.linkverse.exceptions.ApiException;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class CacheFallbackTest {
    @Test
    void redisFailureBecomesCacheMissAndTripsShortCircuit() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new IllegalStateException("offline"));
        LinkCache cache = new LinkCache(redis, new ObjectMapper(), 60);
        assertThat(cache.get("abc", 1)).isEmpty();
        assertThat(cache.get("abc", 1)).isEmpty();
        assertThat(cache.stats().failures()).isEqualTo(1);
        assertThat(cache.stats().misses()).isEqualTo(2);
        verify(redis, times(1)).opsForValue();
    }

    @Test
    void localRateLimitStillEnforcedWhenRedisFails() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RateLimiter rate = new RateLimiter(redis, 2);
        rate.check("one");
        rate.check("one");
        assertThatThrownBy(() -> rate.check("one"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Too many requests");
        rate.check("different");
    }
}
