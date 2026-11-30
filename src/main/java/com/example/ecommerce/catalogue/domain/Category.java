package com.example.ecommerce.catalogue.domain;

import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CategoryId;

import java.time.Instant;
import java.util.Objects;

public final class Category extends AggregateRoot {

    private final CategoryId id;
    private String name;
    private final CategoryId parentId;
    private CategoryStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    private Category(CategoryId id, String name, CategoryId parentId, CategoryStatus status,
                     Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.name = name;
        this.parentId = parentId;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static Category create(CategoryId id, String name, CategoryId parentId, Instant now) {
        return new Category(id, requireName(name), parentId, CategoryStatus.ACTIVE, now, now);
    }

    public static Category restore(CategoryId id, String name, CategoryId parentId, CategoryStatus status,
                                   Instant createdAt, Instant updatedAt) {
        return new Category(id, name, parentId, status, createdAt, updatedAt);
    }

    public void rename(String newName, Instant now) {
        this.name = requireName(newName);
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        this.status = CategoryStatus.INACTIVE;
        this.updatedAt = now;
    }

    public void ensureActive() {
        if (status != CategoryStatus.ACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.CATEGORY_NOT_FOUND, "category is inactive");
        }
    }

    private static String requireName(String value) {
        if (value == null) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "category.name.invalid");
        }
        String name = value.trim();
        if (name.isEmpty() || name.length() > 100) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "category.name.invalid");
        }
        return name;
    }

    public CategoryId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public CategoryId parentId() {
        return parentId;
    }

    public CategoryStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
