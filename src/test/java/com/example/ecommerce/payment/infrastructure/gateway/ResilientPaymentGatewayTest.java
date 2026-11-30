package com.example.ecommerce.payment.infrastructure.gateway;

import com.example.ecommerce.payment.application.port.PaymentGateway;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The resilience policy is a business rule: a slow or failing provider must produce an ambiguous
 * outcome, never a decline, because a decline triggers compensation that releases stock and cancels
 * an order that may already be paid for.
 */
class ResilientPaymentGatewayTest {

    private static final Money AMOUNT = Money.of("25.00", Currency.USD);

    @Test
    void slowProviderBecomesAmbiguousNotDeclined() {
        PaymentGateway slow = new PaymentGateway() {
            @Override
            public AuthorizationResult authorize(AuthorizationRequest request) {
                try {
                    Thread.sleep(5_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return new AuthorizationResult.Approved("late");
            }

            @Override
            public ProviderStatus fetchStatus(String providerReference) {
                return new ProviderStatus.NotFound();
            }
        };

        ResilientPaymentGateway gateway = ResilientPaymentGateway.around(slow, Duration.ofMillis(200));
        try {
            PaymentGateway.AuthorizationResult result =
                    gateway.authorize(new PaymentGateway.AuthorizationRequest(UUID.randomUUID(), AMOUNT, "key"));
            assertThat(result).isInstanceOf(PaymentGateway.AuthorizationResult.Ambiguous.class);
        } finally {
            gateway.close();
        }
    }

    @Test
    void failingProviderBecomesProviderError() {
        PaymentGateway failing = new PaymentGateway() {
            @Override
            public AuthorizationResult authorize(AuthorizationRequest request) {
                throw new IllegalStateException("provider exploded");
            }

            @Override
            public ProviderStatus fetchStatus(String providerReference) {
                return new ProviderStatus.NotFound();
            }
        };

        ResilientPaymentGateway gateway = ResilientPaymentGateway.around(failing, Duration.ofSeconds(1));
        try {
            PaymentGateway.AuthorizationResult result =
                    gateway.authorize(new PaymentGateway.AuthorizationRequest(UUID.randomUUID(), AMOUNT, "key"));
            assertThat(result).isInstanceOf(PaymentGateway.AuthorizationResult.ProviderError.class);
        } finally {
            gateway.close();
        }
    }

    @Test
    void healthyProviderPassesThroughUnchanged() {
        PaymentGateway healthy = new PaymentGateway() {
            @Override
            public AuthorizationResult authorize(AuthorizationRequest request) {
                return new AuthorizationResult.Approved("ref-1");
            }

            @Override
            public ProviderStatus fetchStatus(String providerReference) {
                return new ProviderStatus.Approved(providerReference);
            }
        };

        ResilientPaymentGateway gateway = ResilientPaymentGateway.around(healthy, Duration.ofSeconds(1));
        try {
            PaymentGateway.AuthorizationResult result =
                    gateway.authorize(new PaymentGateway.AuthorizationRequest(UUID.randomUUID(), AMOUNT, "key"));
            assertThat(result).isEqualTo(new PaymentGateway.AuthorizationResult.Approved("ref-1"));
        } finally {
            gateway.close();
        }
    }
}
