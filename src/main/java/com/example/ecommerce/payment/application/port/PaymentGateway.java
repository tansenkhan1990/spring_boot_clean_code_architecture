package com.example.ecommerce.payment.application.port;

import com.example.ecommerce.shared.domain.Money;

import java.util.UUID;

/**
 * External payment provider. Implementations must never be called inside a database transaction
 * and must send an idempotency key so that a retried authorization cannot charge twice.
 */
public interface PaymentGateway {

    AuthorizationResult authorize(AuthorizationRequest request);

    ProviderStatus fetchStatus(String providerReference);

    record AuthorizationRequest(UUID paymentId, Money amount, String idempotencyKey) {
    }

    sealed interface AuthorizationResult {

        record Approved(String providerReference) implements AuthorizationResult {
        }

        record Declined(String declineCode) implements AuthorizationResult {
        }

        /** Timeout, 5xx after retries, or an unreadable response: the outcome is unknown. */
        record Ambiguous(String reason) implements AuthorizationResult {
        }

        record ProviderError(String reason) implements AuthorizationResult {
        }
    }

    sealed interface ProviderStatus {

        record Approved(String providerReference) implements ProviderStatus {
        }

        record Declined(String declineCode) implements ProviderStatus {
        }

        record NotFound() implements ProviderStatus {
        }

        record Unknown(String reason) implements ProviderStatus {
        }
    }
}
