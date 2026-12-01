package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.domain.ErrorCode;
import org.springframework.http.HttpStatus;

import java.util.Map;

/**
 * The single place where a transport-agnostic {@link ErrorCode} becomes an HTTP status. Keeping
 * this mapping in the web layer is what lets the domain and application layers stay free of HTTP
 * concerns while still producing a consistent API.
 */
public final class ErrorCodeStatus {

    private static final Map<ErrorCode, HttpStatus> STATUSES = Map.ofEntries(
            Map.entry(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST),
            Map.entry(ErrorCode.INVALID_ARGUMENT, HttpStatus.BAD_REQUEST),

            Map.entry(ErrorCode.INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.INVALID_TOKEN, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.INVALID_REFRESH_TOKEN, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.REFRESH_TOKEN_REUSED, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.TOO_MANY_ATTEMPTS, HttpStatus.UNAUTHORIZED),
            Map.entry(ErrorCode.INVALID_SIGNATURE, HttpStatus.UNAUTHORIZED),

            Map.entry(ErrorCode.ACCESS_DENIED, HttpStatus.FORBIDDEN),
            Map.entry(ErrorCode.ACCOUNT_LOCKED, HttpStatus.FORBIDDEN),
            Map.entry(ErrorCode.ACCOUNT_DISABLED, HttpStatus.FORBIDDEN),

            Map.entry(ErrorCode.PRODUCT_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.CATEGORY_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.CUSTOMER_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.INVENTORY_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.CART_ITEM_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.ORDER_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.PAYMENT_NOT_FOUND, HttpStatus.NOT_FOUND),
            Map.entry(ErrorCode.UNKNOWN_PAYMENT, HttpStatus.NOT_FOUND),

            Map.entry(ErrorCode.EMAIL_ALREADY_REGISTERED, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.PRODUCT_NAME_TAKEN, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.CATEGORY_HAS_ACTIVE_PRODUCTS, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.INSUFFICIENT_STOCK, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.RESERVATION_NOT_ACTIVE, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.RESERVATION_EXPIRED, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.CART_EMPTY, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.CART_NOT_ACTIVE, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.CART_CHANGED, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.PRICE_CHANGED, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.ORDER_ALREADY_PAID, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.ORDER_CANCELLED, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.PAYMENT_ALREADY_FINAL, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.CHECKOUT_IN_PROGRESS, HttpStatus.CONFLICT),
            Map.entry(ErrorCode.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST, HttpStatus.CONFLICT),

            Map.entry(ErrorCode.INVALID_PRICE, HttpStatus.UNPROCESSABLE_CONTENT),
            Map.entry(ErrorCode.INVALID_CURRENCY, HttpStatus.UNPROCESSABLE_CONTENT),
            Map.entry(ErrorCode.INVALID_QUANTITY, HttpStatus.UNPROCESSABLE_CONTENT),
            Map.entry(ErrorCode.CURRENCY_MISMATCH, HttpStatus.UNPROCESSABLE_CONTENT),
            Map.entry(ErrorCode.PRODUCT_NOT_PURCHASABLE, HttpStatus.UNPROCESSABLE_CONTENT),
            Map.entry(ErrorCode.QUANTITY_EXCEEDS_AVAILABLE, HttpStatus.UNPROCESSABLE_CONTENT),
            Map.entry(ErrorCode.IDEMPOTENCY_KEY_INVALID, HttpStatus.UNPROCESSABLE_CONTENT),

            Map.entry(ErrorCode.PAYMENT_DECLINED, HttpStatus.PAYMENT_REQUIRED),
            Map.entry(ErrorCode.PAYMENT_PENDING, HttpStatus.ACCEPTED),
            Map.entry(ErrorCode.PAYMENT_PROVIDER_ERROR, HttpStatus.BAD_GATEWAY));

    private ErrorCodeStatus() {
    }

    public static HttpStatus of(ErrorCode code) {
        return STATUSES.getOrDefault(code, HttpStatus.UNPROCESSABLE_CONTENT);
    }
}
