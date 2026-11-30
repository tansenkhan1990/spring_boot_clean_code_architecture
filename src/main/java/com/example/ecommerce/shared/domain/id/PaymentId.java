package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record PaymentId(UUID value) implements TypedId {
    public PaymentId {
        TypedId.require(value, "Payment");
    }
}
