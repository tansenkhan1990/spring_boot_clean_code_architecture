package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record CustomerId(UUID value) implements TypedId {
    public CustomerId {
        TypedId.require(value, "Customer");
    }
}
