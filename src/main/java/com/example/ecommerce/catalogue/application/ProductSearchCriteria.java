package com.example.ecommerce.catalogue.application;

import com.example.ecommerce.catalogue.domain.ProductStatus;
import com.example.ecommerce.shared.domain.id.CategoryId;

public record ProductSearchCriteria(
        String nameContains,
        CategoryId categoryId,
        ProductStatus status,
        int page,
        int size,
        SortBy sortBy,
        boolean ascending) {

    public ProductSearchCriteria {
        if (page < 0) {
            throw new IllegalArgumentException("page.invalid");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size.invalid");
        }
        if (sortBy == null) {
            sortBy = SortBy.CREATED_AT;
        }
    }

    public ProductSearchCriteria withStatus(ProductStatus newStatus) {
        return new ProductSearchCriteria(nameContains, categoryId, newStatus, page, size, sortBy, ascending);
    }

    public enum SortBy {
        NAME,
        PRICE,
        CREATED_AT
    }
}
