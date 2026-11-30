package com.example.ecommerce.shared.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A business fact raised by an aggregate. Domain events carry no transport concern: no Kafka
 * headers, no JSON. The messaging adapter owns the envelope and serialisation.
 */
public interface DomainEvent {

    String eventType();

    String aggregateType();

    UUID aggregateId();

    Instant occurredAt();

    /** Flat payload data; values are strings, numbers, booleans, maps or lists of those. */
    Map<String, Object> payload();
}
