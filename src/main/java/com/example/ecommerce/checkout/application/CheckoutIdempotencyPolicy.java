package com.example.ecommerce.checkout.application;

import com.example.ecommerce.shared.domain.id.CustomerId;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/** Key shape and request fingerprint rules for an idempotent checkout. */
final class CheckoutIdempotencyPolicy {

    static final String OPERATION = "CHECKOUT";

    private static final Pattern KEY_SHAPE = Pattern.compile("^[A-Za-z0-9_.:-]{16,128}$");

    private CheckoutIdempotencyPolicy() {
    }

    static boolean isValidKey(String idempotencyKey) {
        return idempotencyKey != null && KEY_SHAPE.matcher(idempotencyKey).matches();
    }

    static String fingerprint(CustomerId customerId, Long expectedCartVersion) {
        String canonical = "CHECKOUT|" + customerId.value() + "|"
                + (expectedCartVersion == null ? "" : expectedCartVersion);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
