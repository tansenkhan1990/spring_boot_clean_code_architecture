package com.example.ecommerce.catalogue.api;

import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

/**
 * Published product view used by other modules. It is a point-in-time snapshot: checkout re-reads
 * it inside its transaction and compares what is stored in the cart.
 */
public record ProductSnapshot(ProductId productId, String name, Money unitPrice, boolean purchasable,
                              CategoryId categoryId) {
}
