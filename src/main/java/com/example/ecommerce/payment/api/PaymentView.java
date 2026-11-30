package com.example.ecommerce.payment.api;

import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.shared.domain.Money;

import java.time.Instant;
import java.util.UUID;

public record PaymentView(
        UUID paymentId,
        UUID orderId,
        UUID customerId,
        Money amount,
        String status,
        String provider,
        String providerReference,
        Instant createdAt,
        Instant updatedAt) {

    /** The single projection from the aggregate to the published view, shared by every use case. */
    public static PaymentView from(Payment payment) {
        return new PaymentView(payment.id().value(), payment.orderId(), payment.customerId().value(),
                payment.amount(), payment.status().name(), payment.provider(),
                payment.providerReference().orElse(null), payment.createdAt(), payment.updatedAt());
    }
}
