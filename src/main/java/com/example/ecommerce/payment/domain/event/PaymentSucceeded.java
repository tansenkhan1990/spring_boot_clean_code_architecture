package com.example.ecommerce.payment.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record PaymentSucceeded(UUID paymentId, UUID orderId, String amount, String currency,
                               String providerReference, Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "payment.payment.succeeded.v1";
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
                "amount", Map.of("amount", amount, "currency", currency),
                "providerReference", providerReference == null ? "" : providerReference);
    }
}
