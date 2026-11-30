package com.example.ecommerce.inventory.domain;

import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.InvariantViolation;
import com.example.ecommerce.shared.domain.id.InventoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.time.Instant;
import java.util.Objects;

/**
 * Stock for one product. All mutations are guarded by {@code FOR UPDATE} loading in the adapter,
 * and the database carries the same invariants as check constraints.
 */
public final class InventoryItem extends AggregateRoot {

    private final InventoryId id;
    private final ProductId productId;
    private int onHandQuantity;
    private int reservedQuantity;
    private final Instant createdAt;
    private Instant updatedAt;

    private InventoryItem(InventoryId id, ProductId productId, int onHandQuantity, int reservedQuantity,
                          Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.productId = productId;
        this.onHandQuantity = onHandQuantity;
        this.reservedQuantity = reservedQuantity;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static InventoryItem receive(InventoryId id, ProductId productId, int quantity, Instant now) {
        requirePositive(quantity);
        return new InventoryItem(id, productId, quantity, 0, now, now);
    }

    public static InventoryItem restore(InventoryId id, ProductId productId, int onHand, int reserved,
                                        Instant createdAt, Instant updatedAt) {
        if (onHand < 0 || reserved < 0 || reserved > onHand) {
            throw new InvariantViolation("stock state is inconsistent for product " + productId.value());
        }
        return new InventoryItem(id, productId, onHand, reserved, createdAt, updatedAt);
    }

    public int available() {
        return onHandQuantity - reservedQuantity;
    }

    public void addStock(int quantity, Instant now) {
        requirePositive(quantity);
        this.onHandQuantity += quantity;
        this.updatedAt = now;
    }

    /** Reserves units or rejects the whole reservation; there is no partial reservation. */
    public void reserve(int quantity, Instant now) {
        requirePositive(quantity);
        if (available() < quantity) {
            throw new BusinessRuleViolation(ErrorCode.INSUFFICIENT_STOCK,
                    "requested %d but only %d available for product %s"
                            .formatted(quantity, available(), productId.value()));
        }
        this.reservedQuantity += quantity;
        this.updatedAt = now;
    }

    public void release(int quantity, Instant now) {
        requirePositive(quantity);
        if (reservedQuantity < quantity) {
            throw new InvariantViolation("releasing more than reserved for product " + productId.value());
        }
        this.reservedQuantity -= quantity;
        this.updatedAt = now;
    }

    /** Commits a reservation: the units leave the warehouse (on hand and reserved both drop). */
    public void commit(int quantity, Instant now) {
        requirePositive(quantity);
        if (reservedQuantity < quantity) {
            throw new InvariantViolation("committing more than reserved for product " + productId.value());
        }
        this.reservedQuantity -= quantity;
        this.onHandQuantity -= quantity;
        if (onHandQuantity < 0) {
            throw new InvariantViolation("on-hand quantity became negative for product " + productId.value());
        }
        this.updatedAt = now;
    }

    private static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_QUANTITY, "quantity must be positive");
        }
    }

    public InventoryId id() {
        return id;
    }

    public ProductId productId() {
        return productId;
    }

    public int onHandQuantity() {
        return onHandQuantity;
    }

    public int reservedQuantity() {
        return reservedQuantity;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return Objects.requireNonNull(updatedAt);
    }
}
