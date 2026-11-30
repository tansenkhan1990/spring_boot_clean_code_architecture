package com.example.ecommerce.shared.application.port;

import java.time.Duration;

/** Distributed-friendly rate limiting port. Implementations may be in-memory (single node) or Redis. */
public interface RateLimiter {

    RateLimitDecision tryAcquire(String bucketKey, int limit, Duration window);

    record RateLimitDecision(boolean allowed, long remaining, Duration retryAfter) {

        public static RateLimitDecision allow(long remaining) {
            return new RateLimitDecision(true, remaining, Duration.ZERO);
        }

        public static RateLimitDecision deny(Duration retryAfter) {
            return new RateLimitDecision(false, 0, retryAfter);
        }
    }
}
