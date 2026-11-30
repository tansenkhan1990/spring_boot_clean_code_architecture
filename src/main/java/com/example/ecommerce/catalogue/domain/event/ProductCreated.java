package com.example.ecommerce.catalogue.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ProductCreated(UUID productId, String name, String amount, String currency,
                             Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "catalogue.product.created.v1";
    }

    @Override
    public String aggregateType() {
        return "product";
    }

    @Override
    public UUID aggregateId() {
        return productId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("productId", productId.toString(), "name", name,
                "unitPrice", Map.of("amount", amount, "currency", currency));
    }
}
