package com.example.ecommerce.cart.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CartCheckedOut(UUID cartId, UUID customerId, UUID orderId, Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "cart.checkout-started.v1";
    }

    @Override
    public String aggregateType() {
        return "cart";
    }

    @Override
    public UUID aggregateId() {
        return cartId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("cartId", cartId.toString(), "customerId", customerId.toString(),
                "orderId", orderId.toString());
    }
}
