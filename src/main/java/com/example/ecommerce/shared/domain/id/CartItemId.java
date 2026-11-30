package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record CartItemId(UUID value) implements TypedId {
    public CartItemId {
        TypedId.require(value, "CartItem");
    }
}
