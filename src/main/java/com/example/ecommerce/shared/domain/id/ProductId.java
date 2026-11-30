package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record ProductId(UUID value) implements TypedId {
    public ProductId {
        TypedId.require(value, "Product");
    }
}
