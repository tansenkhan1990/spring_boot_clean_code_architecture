package com.example.ecommerce.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Typed view of the {@code app.*} configuration. Binding it once keeps the wiring classes free of
 * scattered {@code @Value} lookups and makes a missing property a startup failure rather than a
 * null at first use.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Security security,
        Cache cache,
        Messaging messaging,
        Checkout checkout,
        Payment payment,
        Outbox outbox) {

    public record Jwt(
            String issuer,
            String audience,
            Duration accessTokenTtl,
            Duration refreshTokenTtl,
            String privateKeyPem,
            String publicKeyPem) {
    }

    public record Security(
            List<String> corsAllowedOrigins,
            int loginMaxAttempts,
            Duration loginWindow) {
    }

    public record Cache(
            String type,
            Duration productTtl,
            Duration categoryTtl) {
    }

    public record Messaging(
            String type,
            String topicPrefix,
            Duration inboxRetention) {
    }

    public record Checkout(
            Duration reservationTtl,
            Duration idempotencyTtl,
            Duration claimTtl,
            Duration providerTimeout,
            Duration reservationSweepInterval,
            Duration idempotencyPurgeInterval) {
    }

    public record Payment(
            String provider,
            String webhookSecret,
            Duration reconciliationInterval,
            Simulator simulator) {

        public record Simulator(String declineSuffix, String ambiguousSuffix) {
        }
    }

    public record Outbox(
            int batchSize,
            Duration pollInterval,
            int maxAttempts) {
    }
}
