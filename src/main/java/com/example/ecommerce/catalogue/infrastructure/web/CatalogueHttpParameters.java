package com.example.ecommerce.catalogue.infrastructure.web;

import com.example.ecommerce.catalogue.application.ProductSearchCriteria;
import com.example.ecommerce.catalogue.domain.ProductStatus;

import java.util.Locale;

/** Translates catalogue query-string values into application-layer criteria. */
final class CatalogueHttpParameters {

    private CatalogueHttpParameters() {
    }

    static ProductStatus status(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ProductStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown status: " + status);
        }
    }

    static ProductSearchCriteria.SortBy sortBy(String sort) {
        if (sort == null || sort.isBlank()) {
            return ProductSearchCriteria.SortBy.CREATED_AT;
        }
        String field = sort.split(",")[0].trim();
        return switch (field) {
            case "name" -> ProductSearchCriteria.SortBy.NAME;
            case "price" -> ProductSearchCriteria.SortBy.PRICE;
            case "createdAt" -> ProductSearchCriteria.SortBy.CREATED_AT;
            default -> throw new IllegalArgumentException("unknown sort field: " + field);
        };
    }

    static boolean ascending(String sort) {
        if (sort == null || sort.isBlank()) {
            return false;
        }
        String[] parts = sort.split(",");
        return parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim());
    }
}
