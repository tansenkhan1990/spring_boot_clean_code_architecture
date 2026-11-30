package com.example.ecommerce.order.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record OrderPaid(UUID orderId, UUID customerId, String paymentId, Instant occurredAt)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "order.order.paid.v1";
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
                "paymentId", paymentId == null ? "" : paymentId);
    }
}
