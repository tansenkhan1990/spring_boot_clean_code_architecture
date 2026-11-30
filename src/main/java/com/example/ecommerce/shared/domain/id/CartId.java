package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record CartId(UUID value) implements TypedId {
    public CartId {
        TypedId.require(value, "Cart");
    }
}
