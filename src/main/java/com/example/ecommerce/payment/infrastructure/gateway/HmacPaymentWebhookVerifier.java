package com.example.ecommerce.payment.infrastructure.gateway;

import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * HMAC-SHA256 webhook verification with a constant-time comparison.
 *
 * <p>The signature is computed over the timestamp and raw request body, so the controller must
 * pass both values through untouched. A missing, stale or malformed signature is rejected before
 * any state is read, which keeps an unauthenticated caller from probing payment references.</p>
 */
public final class HmacPaymentWebhookVerifier implements PaymentWebhookVerifier {

    private static final String ALGORITHM = "HmacSHA256";
    private static final Duration TIMESTAMP_TOLERANCE = Duration.ofSeconds(300);

    private final String secret;
    private final Clock clock;

    public HmacPaymentWebhookVerifier(String secret) {
        this(secret, Clock.systemUTC());
    }

    HmacPaymentWebhookVerifier(String secret, Clock clock) {
        this.secret = Objects.requireNonNull(secret, "secret");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public VerifiedWebhook verify(String provider, String rawBody, String signatureHeader,
                                  WebhookHeaders headers) {
        if (secret.isBlank()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_SIGNATURE,
                    "webhook signing secret is not configured");
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_SIGNATURE, "missing signature header");
        }
        verifyTimestamp(headers);
        String expected = sign(headers.timestamp() + "." + (rawBody == null ? "" : rawBody));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                normalise(signatureHeader).getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_SIGNATURE, "signature does not match");
        }
        if (headers == null || headers.eventId() == null || headers.paymentReference() == null) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED,
                    "webhook headers eventId and paymentReference are required");
        }
        return new VerifiedWebhook(parseEventId(headers.eventId()), provider, headers.paymentReference(),
                kind(headers.outcome()));
    }

    private VerifiedWebhook.Kind kind(String outcome) {
        if (outcome == null) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "webhook outcome is required");
        }
        return switch (outcome.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "APPROVED", "SUCCEEDED", "PAID" -> VerifiedWebhook.Kind.APPROVED;
            case "DECLINED", "FAILED" -> VerifiedWebhook.Kind.DECLINED;
            default -> throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED,
                    "unsupported webhook outcome: " + outcome);
        };
    }

    private UUID parseEventId(String value) {
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "eventId must be a UUID");
        }
    }

    private void verifyTimestamp(WebhookHeaders headers) {
        if (headers == null || headers.timestamp() == null || headers.timestamp().isBlank()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_SIGNATURE, "missing timestamp header");
        }
        Instant timestamp;
        try {
            timestamp = Instant.parse(headers.timestamp());
        } catch (RuntimeException isoException) {
            try {
                timestamp = Instant.ofEpochSecond(Long.parseLong(headers.timestamp()));
            } catch (RuntimeException epochException) {
                throw new BusinessRuleViolation(ErrorCode.INVALID_SIGNATURE, "timestamp is malformed");
            }
        }
        Duration age = Duration.between(timestamp, clock.instant()).abs();
        if (age.compareTo(TIMESTAMP_TOLERANCE) > 0) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_SIGNATURE, "timestamp is outside the allowed window");
        }
    }

    private String normalise(String signature) {
        String trimmed = signature.trim();
        int separator = trimmed.indexOf('=');
        return separator < 0 ? trimmed : trimmed.substring(separator + 1);
    }

    private String sign(String body) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }
}
