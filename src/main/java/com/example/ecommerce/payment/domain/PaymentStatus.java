package com.example.ecommerce.payment.domain;

public enum PaymentStatus {
    PENDING,
    SUCCEEDED,
    FAILED,
    REQUIRES_RECONCILIATION;

    public boolean isFinal() {
        return this == SUCCEEDED || this == FAILED;
    }
}
