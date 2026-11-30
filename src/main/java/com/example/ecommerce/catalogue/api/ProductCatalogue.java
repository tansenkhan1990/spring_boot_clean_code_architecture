package com.example.ecommerce.catalogue.api;

import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** The catalogue module's published contract; the only catalogue package other modules may import. */
public interface ProductCatalogue {

    Optional<ProductSnapshot> find(ProductId productId);

    ProductSnapshot require(ProductId productId);

    List<ProductSnapshot> requireAll(Collection<ProductId> productIds);
}
