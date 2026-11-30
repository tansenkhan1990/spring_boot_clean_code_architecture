package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record OrderId(UUID value) implements TypedId {
    public OrderId {
        TypedId.require(value, "Order");
    }
}
