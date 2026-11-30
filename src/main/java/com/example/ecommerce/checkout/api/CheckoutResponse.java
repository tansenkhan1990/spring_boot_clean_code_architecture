package com.example.ecommerce.checkout.api;

/**
 * What the checkout use case returns: an HTTP status and a canonical JSON body. Storing the body
 * (rather than re-rendering it) is what makes an idempotent replay byte-for-byte consistent with
 * the original response.
 */
public record CheckoutResponse(int httpStatus, String jsonBody, boolean replayed) {
}
