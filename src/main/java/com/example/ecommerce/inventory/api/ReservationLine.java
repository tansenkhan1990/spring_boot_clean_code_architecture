package com.example.ecommerce.inventory.api;

import com.example.ecommerce.shared.domain.id.ProductId;

public record ReservationLine(ProductId productId, int quantity) {
}
