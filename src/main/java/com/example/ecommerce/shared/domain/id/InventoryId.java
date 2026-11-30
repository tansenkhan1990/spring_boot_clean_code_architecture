package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record InventoryId(UUID value) implements TypedId {
    public InventoryId {
        TypedId.require(value, "Inventory");
    }
}
