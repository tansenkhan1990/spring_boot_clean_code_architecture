package com.example.ecommerce.payment.domain;

import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PaymentTest {

    @Test
    void recordsAttemptWithPortProvidedId() {
        Payment payment = Payment.createPending(
                new PaymentId(UUID.randomUUID()),
                UUID.randomUUID(),
                new CustomerId(UUID.randomUUID()),
                Money.of("10.00", Currency.EUR),
                "simulator",
                "checkout-key",
                Instant.parse("2026-01-01T00:00:00Z"));
        UUID attemptId = UUID.randomUUID();

        int attemptNumber = payment.startAttempt(attemptId, Instant.parse("2026-01-01T00:00:01Z"));

        assertThat(attemptNumber).isEqualTo(1);
        assertThat(payment.attempts()).hasSize(1);
        assertThat(payment.attempts().getFirst().id()).isEqualTo(attemptId);
        assertThat(payment.attempts().getFirst().outcome()).isNull();
    }
}
