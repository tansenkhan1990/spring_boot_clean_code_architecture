package com.example.ecommerce.cart.application.usecase;

import com.example.ecommerce.cart.api.CartLine;
import com.example.ecommerce.cart.api.CartSnapshot;
import com.example.ecommerce.cart.application.port.CartRepository;
import com.example.ecommerce.cart.domain.ShoppingCart;
import com.example.ecommerce.catalogue.api.ProductCatalogue;
import com.example.ecommerce.catalogue.api.ProductSnapshot;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CartId;
import com.example.ecommerce.shared.domain.id.CartItemId;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.List;
import java.util.Optional;

/**
 * Cart reads and line mutations.
 *
 * <p>Prices and names are snapshotted from the catalogue at add time for display only; checkout
 * re-prices authoritatively, so a stale snapshot can never change what a customer is charged.</p>
 */
public final class CartUseCases {

    private final CartRepository carts;
    private final ProductCatalogue catalogue;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public CartUseCases(CartRepository carts, ProductCatalogue catalogue, UnitOfWork unitOfWork,
                        IdGenerator idGenerator, Clock clock) {
        this.carts = carts;
        this.catalogue = catalogue;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /** Returns the active cart, creating an empty one on first access. */
    public UseCaseResult<CartSnapshot> getOrCreate(CustomerId customerId) {
        return unitOfWork.inTransaction(() -> {
            ShoppingCart cart = carts.findActiveByCustomerId(customerId)
                    .orElseGet(() -> {
                        ShoppingCart created = ShoppingCart.create(new CartId(idGenerator.nextId()), customerId,
                                clock.now());
                        carts.save(created);
                        return created;
                    });
            return UseCaseResult.ok(toSnapshot(cart));
        });
    }

    public UseCaseResult<CartSnapshot> addItem(CustomerId customerId, ProductId productId, int quantity) {
        try {
            if (quantity < 1) {
                return UseCaseResult.fail(ErrorCode.INVALID_QUANTITY, "quantity must be positive");
            }
            ProductSnapshot product = catalogue.require(productId);
            if (!product.purchasable()) {
                return UseCaseResult.fail(ErrorCode.PRODUCT_NOT_PURCHASABLE, "product is not purchasable");
            }
            return unitOfWork.inTransaction(() -> {
                ShoppingCart cart = requireActiveCart(customerId);
                cart.addItem(new CartItemId(idGenerator.nextId()), product.productId(), product.name(),
                        product.unitPrice(), quantity, clock.now());
                carts.save(cart);
                return UseCaseResult.ok(toSnapshot(cart));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    public UseCaseResult<CartSnapshot> changeQuantity(CustomerId customerId, CartItemId itemId, int quantity) {
        try {
            return unitOfWork.inTransaction(() -> {
                ShoppingCart cart = requireActiveCart(customerId);
                cart.changeQuantity(itemId, quantity, clock.now());
                carts.save(cart);
                return UseCaseResult.ok(toSnapshot(cart));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    public UseCaseResult<CartSnapshot> removeItem(CustomerId customerId, CartItemId itemId) {
        try {
            return unitOfWork.inTransaction(() -> {
                ShoppingCart cart = requireActiveCart(customerId);
                cart.removeItem(itemId, clock.now());
                carts.save(cart);
                return UseCaseResult.ok(toSnapshot(cart));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    public UseCaseResult<CartSnapshot> clear(CustomerId customerId) {
        try {
            return unitOfWork.inTransaction(() -> {
                ShoppingCart cart = requireActiveCart(customerId);
                cart.clear(clock.now());
                carts.save(cart);
                return UseCaseResult.ok(toSnapshot(cart));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    private ShoppingCart requireActiveCart(CustomerId customerId) {
        Optional<ShoppingCart> found = carts.findActiveByCustomerIdForUpdate(customerId);
        return found.orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CART_NOT_ACTIVE, "no active cart"));
    }

    private CartSnapshot toSnapshot(ShoppingCart cart) {
        List<CartLine> lines = cart.items().stream()
                .map(item -> new CartLine(item.id().value(), item.productId(), item.productName(),
                        item.unitPrice(), item.quantity()))
                .toList();
        return new CartSnapshot(cart.id().value(), cart.version(), cart.status().name(), cart.currency(),
                lines, cart.itemCount(), cart.subtotal());
    }
}
