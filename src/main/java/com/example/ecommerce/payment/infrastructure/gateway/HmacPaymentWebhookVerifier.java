package com.example.ecommerce.payment.infrastructure.gateway;

import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * HMAC-SHA256 webhook verification with a constant-time comparison.
 *
 * <p>The signature is computed over the raw request body, so the controller must pass the body
 * through untouched. A missing or malformed signature is rejected before any state is read, which
 * is what keeps an unauthenticated caller from probing payment references.</p>
 */
public final class HmacPaymentWebhookVerifier implements PaymentWebhookVerifier {

    private static final String ALGORITHM = "HmacSHA256";

    private final String secret;

    public HmacPaymentWebhookVerifier(String secret) {
        this.secret = Objects.requireNonNull(secret, "secret");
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
        String expected = sign(rawBody == null ? "" : rawBody);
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
