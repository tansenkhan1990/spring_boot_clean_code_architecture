package com.example.ecommerce.cart.api;

import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.UUID;

public record CartLine(UUID itemId, ProductId productId, String productName, Money unitPrice, int quantity) {

    public Money lineTotal() {
        return unitPrice.times(quantity);
    }
}
