package com.example.ecommerce.shared.infrastructure.ratelimit;

import com.example.ecommerce.shared.application.port.RateLimiter;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * Redis-backed fixed-window limiter for multi-instance deployments. The increment and the expiry
 * are issued in one pipeline so a crash between them cannot leave a counter without a TTL.
 */
public final class RedisRateLimiter implements RateLimiter {

    private final StringRedisTemplate redis;

    public RedisRateLimiter(StringRedisTemplate redis) {
        this.redis = Objects.requireNonNull(redis, "redis");
    }

    @Override
    public RateLimitDecision tryAcquire(String bucketKey, int limit, Duration window) {
        String key = "ratelimit:" + bucketKey;
        List<Object> results = redis.executePipelined((org.springframework.data.redis.core.RedisCallback<Object>) connection -> {
            byte[] rawKey = key.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            connection.stringCommands().incr(rawKey);
            connection.keyCommands().expire(rawKey, Math.max(1, window.toSeconds()));
            return null;
        });
        long count = results.isEmpty() || !(results.getFirst() instanceof Long value) ? 1L : value;
        if (count > limit) {
            Long ttl = redis.getExpire(key);
            Duration retryAfter = ttl == null || ttl <= 0 ? window : Duration.ofSeconds(ttl);
            return RateLimitDecision.deny(retryAfter);
        }
        return RateLimitDecision.allow(limit - count);
    }
}
