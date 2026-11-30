package com.example.ecommerce.order.api;

import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.ProductId;

/** Purchase-time line snapshot supplied by checkout after authoritative re-pricing. */
public record OrderDraftLine(ProductId productId, String productName, Money unitPrice, int quantity) {
}
