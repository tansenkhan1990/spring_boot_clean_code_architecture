package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record CategoryId(UUID value) implements TypedId {
    public CategoryId {
        TypedId.require(value, "Category");
    }
}
