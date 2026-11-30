package com.example.ecommerce.customer.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CustomerRegistered(UUID customerId, UUID accountId, Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "customer.customer.registered.v1";
    }

    @Override
    public String aggregateType() {
        return "customer";
    }

    @Override
    public UUID aggregateId() {
        return customerId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("customerId", customerId.toString(), "accountId", accountId.toString());
    }
}
