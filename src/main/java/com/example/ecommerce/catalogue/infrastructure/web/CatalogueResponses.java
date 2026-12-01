package com.example.ecommerce.catalogue.infrastructure.web;

import com.example.ecommerce.shared.infrastructure.web.MoneyDto;
import com.example.ecommerce.catalogue.domain.Category;
import com.example.ecommerce.catalogue.domain.Product;

import java.time.Instant;
import java.util.UUID;

public final class CatalogueResponses {

    private CatalogueResponses() {
    }

    public record CategoryResponse(UUID id, String name, UUID parentId, String status, Instant createdAt,
                                   Instant updatedAt) {

        public static CategoryResponse from(Category category) {
            return new CategoryResponse(category.id().value(), category.name(),
                    category.parentId() == null ? null : category.parentId().value(), category.status().name(),
                    category.createdAt(), category.updatedAt());
        }
    }

    public record ProductResponse(UUID id, String name, String description, UUID categoryId, MoneyDto price,
                                  String status, Instant createdAt, Instant updatedAt) {

        public static ProductResponse from(Product product) {
            return new ProductResponse(product.id().value(), product.name(), product.description(),
                    product.categoryId().value(), MoneyDto.from(product.price()), product.status().name(),
                    product.createdAt(), product.updatedAt());
        }
    }
}
