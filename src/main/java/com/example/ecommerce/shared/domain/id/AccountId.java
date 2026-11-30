package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record AccountId(UUID value) implements TypedId {
    public AccountId {
        TypedId.require(value, "Account");
    }
}
