package com.example.ecommerce.identity.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AccountRegistered(UUID accountId, String email, Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "identity.account.registered.v1";
    }

    @Override
    public String aggregateType() {
        return "account";
    }

    @Override
    public UUID aggregateId() {
        return accountId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("accountId", accountId.toString(), "email", email);
    }
}
