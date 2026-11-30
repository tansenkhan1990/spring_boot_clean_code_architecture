package com.example.ecommerce.checkout.application;

import com.example.ecommerce.shared.application.JsonText;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Builds the canonical checkout response bodies stored for idempotent replay. */
final class CheckoutBodies {

    private CheckoutBodies() {
    }

    static String paid(UUID orderId, UUID paymentId, BigDecimal amount, String currency) {
        Map<String, Object> body = base("PAID", orderId, paymentId);
        body.put("amount", Map.of("amount", amount.toPlainString(), "currency", currency));
        return JsonText.write(body);
    }

    static String pending(UUID orderId, UUID paymentId, String status, int pollAfterSeconds) {
        Map<String, Object> body = base(status, orderId, paymentId);
        body.put("pollAfterSeconds", pollAfterSeconds);
        return JsonText.write(body);
    }

    static String declined(UUID orderId, UUID paymentId, String declineCode) {
        Map<String, Object> body = base("PAYMENT_FAILED", orderId, paymentId);
        body.put("code", "PAYMENT_DECLINED");
        body.put("declineCode", declineCode == null ? "DECLINED" : declineCode);
        return JsonText.write(body);
    }

    static String insufficientStock(List<Map<String, Object>> items) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", "INSUFFICIENT_STOCK");
        body.put("items", items);
        return JsonText.write(body);
    }

    private static Map<String, Object> base(String status, UUID orderId, UUID paymentId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status);
        body.put("orderId", orderId.toString());
        body.put("paymentId", paymentId.toString());
        return body;
    }
}
