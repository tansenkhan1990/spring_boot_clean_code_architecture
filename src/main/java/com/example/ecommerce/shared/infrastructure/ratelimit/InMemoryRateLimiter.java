package com.example.ecommerce.shared.infrastructure.ratelimit;

import com.example.ecommerce.shared.application.port.RateLimiter;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-process fixed-window limiter. It is the default because it needs no extra infrastructure;
 * {@code app.cache.type=redis} swaps in the Redis-backed implementation for multi-instance
 * deployments, where a per-JVM counter would under-count.
 *
 * <p>The window map is bounded: a limiter keyed by client-controlled values (IP, email, token
 * subject) would otherwise grow without limit and leak memory. Expired windows are swept once the
 * map exceeds {@link #MAX_TRACKED_KEYS}, and the sweep is amortised so it does not run on every
 * request.</p>
 */
public final class InMemoryRateLimiter implements RateLimiter {

    private static final int MAX_TRACKED_KEYS = 100_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Override
    public RateLimitDecision tryAcquire(String bucketKey, int limit, Duration window) {
        long windowMillis = Math.max(1, window.toMillis());
        long now = System.currentTimeMillis();
        Window current = windows.compute(bucketKey, (key, existing) -> {
            if (existing == null || now - existing.startedAtMillis() >= windowMillis) {
                return new Window(now, 1);
            }
            return new Window(existing.startedAtMillis(), existing.count() + 1);
        });

        if (windows.size() > MAX_TRACKED_KEYS) {
            evictExpired(now, windowMillis);
        }

        if (current.count() > limit) {
            long elapsed = now - current.startedAtMillis();
            Duration retryAfter = Duration.ofMillis(Math.max(1, windowMillis - elapsed));
            return RateLimitDecision.deny(retryAfter);
        }
        return RateLimitDecision.allow(limit - current.count());
    }

    private void evictExpired(long now, long windowMillis) {
        Iterator<Map.Entry<String, Window>> entries = windows.entrySet().iterator();
        while (entries.hasNext()) {
            if (now - entries.next().getValue().startedAtMillis() >= windowMillis) {
                entries.remove();
            }
        }
    }

    private record Window(long startedAtMillis, int count) {
    }
}
