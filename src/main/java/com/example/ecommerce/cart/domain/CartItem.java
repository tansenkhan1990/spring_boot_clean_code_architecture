package com.example.ecommerce.cart.domain;

import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CartItemId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.Objects;

/** A cart line. Name and unit price are snapshots for display; checkout re-prices authoritatively. */
public final class CartItem {

    static final int MAX_QUANTITY = 99;

    private final CartItemId id;
    private final ProductId productId;
    private final String productName;
    private Money unitPrice;
    private int quantity;

    CartItem(CartItemId id, ProductId productId, String productName, Money unitPrice, int quantity) {
        this.id = id;
        this.productId = productId;
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    /** Rehydration for the persistence adapter; performs no validation beyond non-null state. */
    public static CartItem restore(CartItemId id, ProductId productId, String productName, Money unitPrice,
                                   int quantity) {
        return new CartItem(Objects.requireNonNull(id, "id"), Objects.requireNonNull(productId, "productId"),
                Objects.requireNonNull(productName, "productName"), Objects.requireNonNull(unitPrice, "unitPrice"),
                quantity);
    }

    void increaseQuantity(int delta) {
        int updated = quantity + delta;
        if (updated > MAX_QUANTITY) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_QUANTITY,
                    "quantity cannot exceed " + MAX_QUANTITY);
        }
        this.quantity = updated;
    }

    void changeQuantity(int newQuantity) {
        if (newQuantity < 1 || newQuantity > MAX_QUANTITY) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_QUANTITY,
                    "quantity must be between 1 and " + MAX_QUANTITY);
        }
        this.quantity = newQuantity;
    }

    void refreshPrice(Money price) {
        this.unitPrice = Objects.requireNonNull(price, "price");
    }

    public Money lineTotal() {
        return unitPrice.times(quantity);
    }

    public CartItemId id() {
        return id;
    }

    public ProductId productId() {
        return productId;
    }

    public String productName() {
        return productName;
    }

    public Money unitPrice() {
        return unitPrice;
    }

    public int quantity() {
        return quantity;
    }
}
