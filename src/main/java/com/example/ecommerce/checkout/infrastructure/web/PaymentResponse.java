package com.example.ecommerce.checkout.infrastructure.web;

import com.example.ecommerce.shared.infrastructure.web.MoneyDto;
import com.example.ecommerce.payment.api.PaymentView;

import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        UUID orderId,
        UUID customerId,
        MoneyDto amount,
        String status,
        String provider,
        String providerReference,
        Instant createdAt,
        Instant updatedAt) {

    public static PaymentResponse from(PaymentView payment) {
        return new PaymentResponse(payment.paymentId(), payment.orderId(), payment.customerId(),
                MoneyDto.from(payment.amount()), payment.status(), payment.provider(),
                payment.providerReference(), payment.createdAt(), payment.updatedAt());
    }
}
