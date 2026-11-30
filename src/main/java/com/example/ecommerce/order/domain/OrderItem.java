package com.example.ecommerce.order.domain;

import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.OrderItemId;
import com.example.ecommerce.shared.domain.id.ProductId;

/**
 * Purchase-time snapshot of a product line. It is never re-read from the catalogue, so an order
 * keeps its historical name and price after the catalogue changes.
 */
public record OrderItem(OrderItemId id, ProductId productId, String productName, Money unitPrice, int quantity) {

    public OrderItem {
        if (quantity < 1 || quantity > 99) {
            throw new IllegalArgumentException("orderItem.quantity.invalid");
        }
    }

    public Money lineTotal() {
        return unitPrice.times(quantity);
    }
}
