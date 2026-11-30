package com.example.ecommerce.shared.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Transactional outbox. {@link #append} must be called inside the same transaction as the state
 * change it describes; the dispatcher publishes later and tolerates duplicate delivery.
 */
public interface OutboxStore {

    void append(com.example.ecommerce.shared.domain.DomainEvent event);

    List<OutboxRecord> claimPending(int limit, Instant now);

    void markPublished(List<UUID> ids, Instant now);

    void markFailed(UUID id, Instant nextAttemptAt, String error, int maxAttempts);

    long pendingCount();

    Optional<Instant> oldestPendingCreatedAt();
}
