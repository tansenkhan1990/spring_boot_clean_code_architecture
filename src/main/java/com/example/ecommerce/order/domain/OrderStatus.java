package com.example.ecommerce.order.domain;

public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    CANCELLED,
    PAYMENT_FAILED;

    public boolean isFinal() {
        return this == PAID || this == CANCELLED;
    }
}
