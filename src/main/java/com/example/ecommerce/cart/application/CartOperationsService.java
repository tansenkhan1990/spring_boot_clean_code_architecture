package com.example.ecommerce.cart.application;

import com.example.ecommerce.cart.api.CartLine;
import com.example.ecommerce.cart.api.CartOperations;
import com.example.ecommerce.cart.api.CartSnapshot;
import com.example.ecommerce.cart.application.port.CartRepository;
import com.example.ecommerce.cart.domain.CartItem;
import com.example.ecommerce.cart.domain.ShoppingCart;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.util.List;
import java.util.UUID;

public final class CartOperationsService implements CartOperations {

    private final CartRepository carts;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public CartOperationsService(CartRepository carts, UnitOfWork unitOfWork, Clock clock) {
        this.carts = carts;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    @Override
    public CartSnapshot snapshot(CustomerId customerId) {
        return toSnapshot(unitOfWork.inReadOnlyTransaction(() -> carts.findActiveByCustomerId(customerId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CART_NOT_ACTIVE, "no active cart"))));
    }

    @Override
    public CartSnapshot requireCheckoutable(CustomerId customerId) {
        return toSnapshot(unitOfWork.inTransaction(() -> {
            ShoppingCart cart = carts.findActiveByCustomerIdForUpdate(customerId)
                    .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CART_NOT_ACTIVE, "no active cart"));
            cart.ensureCheckoutable();
            return cart;
        }));
    }

    @Override
    public void markCheckedOut(CustomerId customerId, UUID orderId) {
        unitOfWork.runInTransaction(() -> {
            ShoppingCart cart = carts.findActiveByCustomerIdForUpdate(customerId)
                    .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CART_NOT_ACTIVE, "no active cart"));
            cart.markCheckedOut(orderId, clock.now());
            carts.save(cart);
        });
    }

    @Override
    public void reactivate(CustomerId customerId) {
        unitOfWork.runInTransaction(() -> carts.findCheckedOutByCustomerId(customerId).ifPresent(cart -> {
            cart.reactivate(clock.now());
            carts.save(cart);
        }));
    }

    private CartSnapshot toSnapshot(ShoppingCart cart) {
        List<CartLine> lines = cart.items().stream()
                .map(this::toLine)
                .toList();
        return new CartSnapshot(cart.id().value(), cart.version(), cart.status().name(), cart.currency(),
                lines, cart.itemCount(), cart.subtotal());
    }

    private CartLine toLine(CartItem item) {
        return new CartLine(item.id().value(), item.productId(), item.productName(), item.unitPrice(),
                item.quantity());
    }
}
