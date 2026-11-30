package com.example.ecommerce.cart.domain;

import com.example.ecommerce.cart.domain.event.CartCheckedOut;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CartId;
import com.example.ecommerce.shared.domain.id.CartItemId;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Cart aggregate. A checked-out cart keeps its lines and becomes read-only instead of being
 * emptied, so a declined payment is compensated by simply reactivating it.
 */
public final class ShoppingCart extends AggregateRoot {

    private final CartId id;
    private final CustomerId customerId;
    private CartStatus status;
    private UUID checkedOutOrderId;
    private Currency currency;
    private final List<CartItem> items;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    private ShoppingCart(CartId id, CustomerId customerId, CartStatus status, UUID checkedOutOrderId,
                         Currency currency, List<CartItem> items, Instant createdAt, Instant updatedAt,
                         long version) {
        this.id = id;
        this.customerId = customerId;
        this.status = status;
        this.checkedOutOrderId = checkedOutOrderId;
        this.currency = currency;
        this.items = new ArrayList<>(items);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static ShoppingCart create(CartId id, CustomerId customerId, Instant now) {
        return new ShoppingCart(id, customerId, CartStatus.ACTIVE, null, null, List.of(), now, now, 0L);
    }

    public static ShoppingCart restore(CartId id, CustomerId customerId, CartStatus status, UUID checkedOutOrderId,
                                       Currency currency, List<CartItem> items, Instant createdAt, Instant updatedAt,
                                       long version) {
        return new ShoppingCart(id, customerId, status, checkedOutOrderId, currency, items, createdAt, updatedAt,
                version);
    }

    public void addItem(CartItemId itemId, ProductId productId, String productName, Money unitPrice, int quantity,
                        Instant now) {
        ensureActive();
        if (quantity < 1) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_QUANTITY, "quantity must be positive");
        }
        requireCurrency(unitPrice);
        Optional<CartItem> existing = items.stream().filter(item -> item.productId().equals(productId)).findFirst();
        if (existing.isPresent()) {
            existing.get().increaseQuantity(quantity);
            existing.get().refreshPrice(unitPrice);
        } else {
            items.add(new CartItem(itemId, productId, productName, unitPrice, quantity));
        }
        touch(now);
    }

    public void changeQuantity(CartItemId itemId, int quantity, Instant now) {
        ensureActive();
        findItem(itemId).changeQuantity(quantity);
        touch(now);
    }

    public void updatePrice(CartItemId itemId, Money price, Instant now) {
        ensureActive();
        findItem(itemId).refreshPrice(price);
        touch(now);
    }

    public void removeItem(CartItemId itemId, Instant now) {
        ensureActive();
        CartItem item = findItem(itemId);
        items.remove(item);
        if (items.isEmpty()) {
            currency = null;
        }
        touch(now);
    }

    public void clear(Instant now) {
        ensureActive();
        items.clear();
        currency = null;
        touch(now);
    }

    public void markCheckedOut(UUID orderId, Instant now) {
        ensureCheckoutable();
        if (status == CartStatus.CHECKED_OUT) {
            throw new BusinessRuleViolation(ErrorCode.CART_NOT_ACTIVE, "cart already checked out");
        }
        this.status = CartStatus.CHECKED_OUT;
        this.checkedOutOrderId = Objects.requireNonNull(orderId, "orderId");
        touch(now);
        record(new CartCheckedOut(id.value(), customerId.value(), orderId, now));
    }

    /** Compensation for a declined payment: the same lines become editable again. */
    public void reactivate(Instant now) {
        if (status == CartStatus.ACTIVE) {
            return;
        }
        this.status = CartStatus.ACTIVE;
        this.checkedOutOrderId = null;
        touch(now);
    }

    public void ensureCheckoutable() {
        ensureActive();
        if (items.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.CART_EMPTY, "cart is empty");
        }
    }

    public Money subtotal() {
        if (items.isEmpty()) {
            return Money.zero(currency == null ? Currency.EUR : currency);
        }
        Money total = Money.zero(currency);
        for (CartItem item : items) {
            total = total.plus(item.lineTotal());
        }
        return total;
    }

    public int itemCount() {
        return items.stream().mapToInt(item -> item.quantity()).sum();
    }

    public Optional<CartItem> item(CartItemId itemId) {
        return items.stream().filter(item -> item.id().equals(itemId)).findFirst();
    }

    private CartItem findItem(CartItemId itemId) {
        return item(itemId).orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CART_ITEM_NOT_FOUND,
                "cart item not found"));
    }

    private void ensureActive() {
        if (status != CartStatus.ACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.CART_NOT_ACTIVE, "cart is not active");
        }
    }

    private void requireCurrency(Money price) {
        if (currency == null) {
            currency = price.currency();
        } else if (currency != price.currency()) {
            throw new BusinessRuleViolation(ErrorCode.CURRENCY_MISMATCH,
                    "cart currency is " + currency + " but item is priced in " + price.currency());
        }
    }

    private void touch(Instant now) {
        this.updatedAt = now;
    }

    public CartId id() {
        return id;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public CartStatus status() {
        return status;
    }

    public UUID checkedOutOrderId() {
        return checkedOutOrderId;
    }

    public Currency currency() {
        return currency;
    }

    public List<CartItem> items() {
        return Collections.unmodifiableList(items);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }
}
