package com.example.ecommerce.shared.application.port;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Durable idempotency for API operations. PostgreSQL uniqueness is the guarantee; a cache may only
 * ever be a fast path in front of it.
 */
public interface IdempotencyStore {

    ClaimResult claim(IdempotencyScope scope, String fingerprint, Instant now, Duration claimTtl);

    void complete(IdempotencyScope scope, String fingerprint, int responseStatus, String responseBody,
                  UUID orderId, UUID paymentId, Instant now);

    Optional<IdempotencyRecord> find(IdempotencyScope scope);

    /**
     * Removes an unfinished claim after an expected business failure, so the same key can be retried
     * immediately instead of waiting for the claim to go stale.
     */
    void release(IdempotencyScope scope, String fingerprint);

    /**
     * Deletes records created before {@code cutoff}. Without this the table grows without bound:
     * every checkout leaves a row that is never read again once its retention window has passed.
     *
     * @return the number of rows deleted
     */
    int deleteCreatedBefore(Instant cutoff, int limit);

    record IdempotencyScope(UUID customerId, String operation, String key) {
    }

    enum ClaimKind {
        /** The caller owns the operation and must execute it. */
        NEW,
        /** A stale claim was taken over; the caller must execute and tolerate prior partial effects. */
        TAKEOVER,
        /** Same key and same request already completed: replay the stored response. */
        REPLAY,
        /** Same key, request still running. */
        IN_PROGRESS,
        /** Same key, different request. */
        FINGERPRINT_CONFLICT
    }

    record ClaimResult(ClaimKind kind, IdempotencyRecord existing) {
    }

    record IdempotencyRecord(
            UUID customerId,
            String operation,
            String key,
            String fingerprint,
            String status,
            int responseStatus,
            String responseBody,
            UUID orderId,
            UUID paymentId,
            int attemptCount) {
    }
}
