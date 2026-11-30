package com.example.ecommerce.shared.application.port;

import java.util.UUID;

/** A durable outbox row, ready to be published by a transport adapter. */
public record OutboxRecord(
        UUID id,
        String aggregateType,
        UUID aggregateId,
        String eventType,
        int eventVersion,
        String topic,
        String partitionKey,
        String payload,
        String headers,
        int attemptCount) {
}
