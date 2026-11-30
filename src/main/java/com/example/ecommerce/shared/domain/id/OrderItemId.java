package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record OrderItemId(UUID value) implements TypedId {
    public OrderItemId {
        TypedId.require(value, "OrderItem");
    }
}
