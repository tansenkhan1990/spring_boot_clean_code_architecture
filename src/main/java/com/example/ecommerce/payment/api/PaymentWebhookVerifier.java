package com.example.ecommerce.payment.api;

import java.util.UUID;

/**
 * Verifies provider webhook authenticity. Implementations must compare signatures in constant time
 * and reject stale timestamps so a captured request cannot be replayed.
 *
 * <p>The simulator adapter reads the reference and outcome from signed headers. A real provider
 * sends a JSON body instead; only the adapter changes.</p>
 */
public interface PaymentWebhookVerifier {

    VerifiedWebhook verify(String provider, String rawBody, String signatureHeader, WebhookHeaders headers);

    record WebhookHeaders(String eventId, String paymentReference, String outcome, String timestamp) {
    }

    record VerifiedWebhook(UUID eventId, String provider, String providerReference, Kind kind) {

        public enum Kind {
            APPROVED,
            DECLINED
        }
    }
}
