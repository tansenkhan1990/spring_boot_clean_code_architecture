package com.example.ecommerce.payment.infrastructure.gateway;

import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HmacPaymentWebhookVerifierTest {

    private static final String SECRET = "test-secret";
    private static final Instant NOW = Instant.parse("2026-12-02T12:00:00Z");

    @Test
    void acceptsAValidTimestampAndSignature() throws Exception {
        HmacPaymentWebhookVerifier verifier =
                new HmacPaymentWebhookVerifier(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));
        String body = "{\"paymentId\":\"123\"}";
        String timestamp = NOW.toString();
        String signature = sign(timestamp + "." + body);
        String eventId = UUID.randomUUID().toString();

        PaymentWebhookVerifier.VerifiedWebhook result = verifier.verify("simulator", body, signature,
                new PaymentWebhookVerifier.WebhookHeaders(eventId, "sim_123", "APPROVED", timestamp));

        assertThat(result.eventId()).isEqualTo(UUID.fromString(eventId));
        assertThat(result.providerReference()).isEqualTo("sim_123");
        assertThat(result.kind()).isEqualTo(PaymentWebhookVerifier.VerifiedWebhook.Kind.APPROVED);
    }

    @Test
    void rejectsAStaleTimestamp() throws Exception {
        HmacPaymentWebhookVerifier verifier =
                new HmacPaymentWebhookVerifier(SECRET, Clock.fixed(NOW, ZoneOffset.UTC));
        String body = "{}";
        String timestamp = "2026-12-02T11:54:59Z";
        String signature = sign(timestamp + "." + body);

        assertThatThrownBy(() -> verifier.verify("simulator", body, signature,
                        new PaymentWebhookVerifier.WebhookHeaders(UUID.randomUUID().toString(),
                                "sim_123", "APPROVED", timestamp)))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting("code")
                .isEqualTo(ErrorCode.INVALID_SIGNATURE);
    }

    private static String sign(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
}
