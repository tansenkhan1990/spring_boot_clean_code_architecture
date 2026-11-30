package com.example.ecommerce.catalogue.domain;

import com.example.ecommerce.catalogue.domain.event.ProductCreated;
import com.example.ecommerce.catalogue.domain.event.ProductDeactivated;
import com.example.ecommerce.catalogue.domain.event.ProductPriceChanged;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.time.Instant;
import java.util.Objects;

/**
 * Product aggregate. Price is immutable in currency; changing currency means a new product.
 * Inactive products can still be read by administrators but are never purchasable.
 */
public final class Product extends AggregateRoot {

    private final ProductId id;
    private String name;
    private String description;
    private CategoryId categoryId;
    private Money price;
    private ProductStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    private Product(ProductId id, String name, String description, CategoryId categoryId, Money price,
                    ProductStatus status, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.categoryId = categoryId;
        this.price = price;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static Product create(ProductId id, String name, String description, CategoryId categoryId,
                                 Money price, boolean published, Instant now) {
        Product product = new Product(id, requireName(name), normaliseDescription(description), categoryId,
                requirePrice(price), published ? ProductStatus.ACTIVE : ProductStatus.DRAFT, now, now);
        product.record(new ProductCreated(id.value(), product.name, price.amount().toPlainString(),
                price.currency().name(), now));
        return product;
    }

    public static Product restore(ProductId id, String name, String description, CategoryId categoryId,
                                  Money price, ProductStatus status, Instant createdAt, Instant updatedAt) {
        return new Product(id, name, description, categoryId, price, status, createdAt, updatedAt);
    }

    public void updateDetails(String name, String description, CategoryId categoryId, Money newPrice,
                              boolean published, Instant now) {
        if (status == ProductStatus.INACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_PURCHASABLE, "inactive product cannot be edited");
        }
        this.name = requireName(name);
        this.description = normaliseDescription(description);
        this.categoryId = Objects.requireNonNull(categoryId, "categoryId");
        boolean priceChanged = !this.price.equals(newPrice);
        if (priceChanged) {
            this.price = requirePrice(newPrice);
        }
        if (published && status == ProductStatus.DRAFT) {
            this.status = ProductStatus.ACTIVE;
        }
        this.updatedAt = now;
        if (priceChanged) {
            record(new ProductPriceChanged(id.value(), newPrice.amount().toPlainString(),
                    newPrice.currency().name(), now));
        }
    }

    public void changePrice(Money newPrice, Instant now) {
        if (status == ProductStatus.INACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_PURCHASABLE, "inactive product cannot be repriced");
        }
        Money validated = requirePrice(newPrice);
        if (validated.equals(price)) {
            return;
        }
        this.price = validated;
        this.updatedAt = now;
        record(new ProductPriceChanged(id.value(), validated.amount().toPlainString(),
                validated.currency().name(), now));
    }

    public void publish(Instant now) {
        if (status == ProductStatus.INACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_PURCHASABLE, "inactive product cannot be published");
        }
        this.status = ProductStatus.ACTIVE;
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        if (status == ProductStatus.INACTIVE) {
            return;
        }
        this.status = ProductStatus.INACTIVE;
        this.updatedAt = now;
        record(new ProductDeactivated(id.value(), now));
    }

    public boolean isPurchasable() {
        return status == ProductStatus.ACTIVE;
    }

    private static String requireName(String value) {
        String name = Objects.requireNonNull(value, "name").trim();
        if (name.isEmpty() || name.length() > 200) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "product.name.invalid");
        }
        return name;
    }

    private static String normaliseDescription(String value) {
        if (value == null) {
            return null;
        }
        String description = value.trim();
        if (description.length() > 4000) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "product.description.too-long");
        }
        return description.isEmpty() ? null : description;
    }

    private static Money requirePrice(Money price) {
        Objects.requireNonNull(price, "price");
        if (!price.isPositive()) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_PRICE, "product price must be positive");
        }
        return price;
    }

    public ProductId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String description() {
        return description;
    }

    public CategoryId categoryId() {
        return categoryId;
    }

    public Money price() {
        return price;
    }

    public ProductStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
