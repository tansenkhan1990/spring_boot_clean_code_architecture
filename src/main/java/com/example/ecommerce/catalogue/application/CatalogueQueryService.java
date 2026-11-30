package com.example.ecommerce.catalogue.application;

import com.example.ecommerce.catalogue.api.ProductCatalogue;
import com.example.ecommerce.catalogue.api.ProductSnapshot;
import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public final class CatalogueQueryService implements ProductCatalogue {

    private final ProductRepository products;

    public CatalogueQueryService(ProductRepository products) {
        this.products = products;
    }

    @Override
    public Optional<ProductSnapshot> find(ProductId productId) {
        return products.findById(productId).map(this::toSnapshot);
    }

    @Override
    public ProductSnapshot require(ProductId productId) {
        return find(productId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_FOUND, "product not found"));
    }

    @Override
    public List<ProductSnapshot> requireAll(Collection<ProductId> productIds) {
        List<ProductSnapshot> found = products.findByIds(productIds).stream().map(this::toSnapshot).toList();
        if (found.size() != productIds.stream().distinct().count()) {
            throw new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_FOUND, "one or more products no longer exist");
        }
        return found;
    }

    public ProductSnapshot toSnapshot(Product product) {
        return new ProductSnapshot(product.id(), product.name(), product.price(), product.isPurchasable(),
                product.categoryId());
    }
}
