package com.example.ecommerce.shared.application.port;

import java.time.Instant;
import java.util.UUID;

/**
 * Durable consumer deduplication. {@link #recordIfNew} must run inside the same transaction as the
 * business effect it guards; the transaction commit is what makes the effect exactly-once.
 */
public interface InboxStore {

    boolean recordIfNew(String consumerName, UUID eventId, String eventType, Instant now);
}
