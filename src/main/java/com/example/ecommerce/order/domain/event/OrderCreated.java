package com.example.ecommerce.order.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OrderCreated(UUID orderId, UUID customerId, UUID paymentId, String amount, String currency,
                           Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "order.order.created.v1";
    }

    @Override
    public String aggregateType() {
        return "order";
    }

    @Override
    public UUID aggregateId() {
        return orderId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("orderId", orderId.toString(), "customerId", customerId.toString(),
                "paymentId", paymentId.toString(),
                "total", Map.of("amount", amount, "currency", currency));
    }
}
