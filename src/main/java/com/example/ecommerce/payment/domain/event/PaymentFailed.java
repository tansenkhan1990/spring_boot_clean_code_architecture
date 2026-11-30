package com.example.ecommerce.payment.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PaymentFailed(UUID paymentId, UUID orderId, String failureCode, Instant occurredAt)
        implements DomainEvent {

    @Override
    public String eventType() {
        return "payment.payment.failed.v1";
    }

    @Override
    public String aggregateType() {
        return "payment";
    }

    @Override
    public UUID aggregateId() {
        return paymentId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("paymentId", paymentId.toString(), "orderId", orderId.toString(),
                "failureCode", failureCode == null ? "UNKNOWN" : failureCode);
    }
}
