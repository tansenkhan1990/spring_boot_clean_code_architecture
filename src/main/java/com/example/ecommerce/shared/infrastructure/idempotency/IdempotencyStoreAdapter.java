package com.example.ecommerce.shared.infrastructure.idempotency;

import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.IdempotencyStore;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * PostgreSQL-backed idempotency. The unique constraint on (customer, operation, key) is the
 * guarantee; the claim state machine makes concurrent duplicates answer 409 instead of creating a
 * second order.
 */
public final class IdempotencyStoreAdapter implements IdempotencyStore {

    private static final String IN_PROGRESS = "IN_PROGRESS";
    private static final String COMPLETED = "COMPLETED";
    private static final String FAILED = "FAILED";

    private final IdempotencyJpaRepository repository;
    private final IdGenerator idGenerator;

    public IdempotencyStoreAdapter(IdempotencyJpaRepository repository, IdGenerator idGenerator) {
        this.repository = repository;
        this.idGenerator = idGenerator;
    }

    @Override
    @Transactional
    public ClaimResult claim(IdempotencyScope scope, String fingerprint, Instant now, Duration claimTtl) {
        String key = scope.key();
        Optional<IdempotencyRecordJpaEntity> existing = repository.findByScope(scope.customerId(),
                scope.operation(), key);
        if (existing.isPresent()) {
            return evaluate(existing.get(), fingerprint, now, claimTtl);
        }

        int inserted = repository.tryInsert(idGenerator.nextId(), scope.customerId(), scope.operation(), key,
                fingerprint, now.plus(claimTtl), now);
        if (inserted > 0) {
            return new ClaimResult(ClaimKind.NEW, null);
        }
        // Another transaction won the insert race; read its row and answer accordingly.
        return repository.findByScope(scope.customerId(), scope.operation(), key)
                .map(record -> evaluate(record, fingerprint, now, claimTtl))
                .orElse(new ClaimResult(ClaimKind.IN_PROGRESS, null));
    }

    private ClaimResult evaluate(IdempotencyRecordJpaEntity record, String fingerprint, Instant now,
                                 Duration claimTtl) {
        if (!record.getRequestFingerprint().equals(fingerprint)) {
            return new ClaimResult(ClaimKind.FINGERPRINT_CONFLICT, toView(record));
        }
        if (COMPLETED.equals(record.getStatus())) {
            return new ClaimResult(ClaimKind.REPLAY, toView(record));
        }
        boolean claimExpired = !record.getClaimExpiresAt().isAfter(now);
        if (FAILED.equals(record.getStatus()) || claimExpired) {
            record.setStatus(IN_PROGRESS);
            record.setClaimExpiresAt(now.plus(claimTtl));
            record.setAttemptCount(record.getAttemptCount() + 1);
            record.setUpdatedAt(now);
            repository.save(record);
            return new ClaimResult(ClaimKind.TAKEOVER, toView(record));
        }
        return new ClaimResult(ClaimKind.IN_PROGRESS, toView(record));
    }

    @Override
    @Transactional
    public void complete(IdempotencyScope scope, String fingerprint, int responseStatus, String responseBody,
                         UUID orderId, UUID paymentId, Instant now) {
        repository.findByScope(scope.customerId(), scope.operation(), scope.key()).ifPresent(record -> {
            if (!record.getRequestFingerprint().equals(fingerprint)) {
                return;
            }
            record.setStatus(COMPLETED);
            record.setResponseStatus(responseStatus);
            record.setResponsePayload(responseBody);
            record.setOrderId(orderId);
            record.setPaymentId(paymentId);
            record.setUpdatedAt(now);
            record.setClaimExpiresAt(now);
            repository.save(record);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> find(IdempotencyScope scope) {
        return repository.findByScope(scope.customerId(), scope.operation(), scope.key()).map(this::toView);
    }

    @Override
    @Transactional
    public void release(IdempotencyScope scope, String fingerprint) {
        repository.findByScope(scope.customerId(), scope.operation(), scope.key()).ifPresent(record -> {
            if (record.getRequestFingerprint().equals(fingerprint) && IN_PROGRESS.equals(record.getStatus())) {
                repository.delete(record);
            }
        });
    }

    @Override
    @Transactional
    public int deleteCreatedBefore(Instant cutoff, int limit) {
        return repository.deleteCreatedBefore(cutoff, Math.max(1, limit));
    }

    private IdempotencyRecord toView(IdempotencyRecordJpaEntity record) {
        return new IdempotencyRecord(record.getCustomerId(), record.getOperation(), record.getIdempotencyKey(),
                record.getRequestFingerprint(), record.getStatus(),
                record.getResponseStatus() == null ? 0 : record.getResponseStatus(),
                record.getResponsePayload(), record.getOrderId(), record.getPaymentId(),
                record.getAttemptCount());
    }
}
