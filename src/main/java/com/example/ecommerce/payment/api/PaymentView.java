package com.example.ecommerce.payment.api;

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
}
