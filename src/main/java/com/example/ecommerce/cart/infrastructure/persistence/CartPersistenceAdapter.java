package com.example.ecommerce.cart.infrastructure.persistence;

import com.example.ecommerce.cart.application.port.CartRepository;
import com.example.ecommerce.cart.domain.CartItem;
import com.example.ecommerce.cart.domain.CartStatus;
import com.example.ecommerce.cart.domain.ShoppingCart;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CartId;
import com.example.ecommerce.shared.domain.id.CartItemId;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Cart persistence. Lines are replaced wholesale on save: the aggregate owns the collection, so
 * the adapter mirrors it rather than trying to diff individual rows.
 */
public final class CartPersistenceAdapter implements CartRepository {

    private final ShoppingCartJpaRepository repository;
    private final OutboxStore outbox;

    public CartPersistenceAdapter(ShoppingCartJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(ShoppingCart cart) {
        ShoppingCartJpaEntity entity = repository.findById(cart.id().value())
                .orElseGet(ShoppingCartJpaEntity::new);
        entity.setId(cart.id().value());
        entity.setCustomerId(cart.customerId().value());
        entity.setStatus(cart.status().name());
        entity.setCheckedOutOrderId(cart.checkedOutOrderId());
        entity.setCurrency(cart.currency() == null ? null : cart.currency().name());
        entity.setCreatedAt(cart.createdAt());
        entity.setUpdatedAt(cart.updatedAt());
        syncItems(entity, cart);
        repository.save(entity);
        cart.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<ShoppingCart> findById(CartId cartId) {
        return repository.findById(cartId.value()).map(this::toDomain);
    }

    @Override
    public Optional<ShoppingCart> findActiveByCustomerId(CustomerId customerId) {
        return repository.findFirstByCustomerIdAndStatusOrderByUpdatedAtDesc(customerId.value(),
                CartStatus.ACTIVE.name()).map(this::toDomain);
    }

    @Override
    public Optional<ShoppingCart> findActiveByCustomerIdForUpdate(CustomerId customerId) {
        return repository.findForUpdate(customerId.value(), CartStatus.ACTIVE.name()).map(this::toDomain);
    }

    @Override
    public Optional<ShoppingCart> findCheckedOutByCustomerId(CustomerId customerId) {
        return repository.findFirstByCustomerIdAndStatusOrderByUpdatedAtDesc(customerId.value(),
                CartStatus.CHECKED_OUT.name()).map(this::toDomain);
    }

    private void syncItems(ShoppingCartJpaEntity entity, ShoppingCart cart) {
        List<CartItemJpaEntity> existing = entity.getItems();
        existing.removeIf(row -> cart.items().stream().noneMatch(item -> item.id().value().equals(row.getId())));
        for (CartItem item : cart.items()) {
            CartItemJpaEntity row = existing.stream()
                    .filter(candidate -> candidate.getId().equals(item.id().value()))
                    .findFirst()
                    .orElseGet(() -> {
                        CartItemJpaEntity created = new CartItemJpaEntity();
                        created.setId(item.id().value());
                        created.setCart(entity);
                        created.setCreatedAt(cart.createdAt());
                        existing.add(created);
                        return created;
                    });
            row.setProductId(item.productId().value());
            row.setProductName(item.productName());
            row.setUnitPrice(item.unitPrice().amount());
            row.setCurrency(item.unitPrice().currency().name());
            row.setQuantity(item.quantity());
            row.setUpdatedAt(cart.updatedAt());
        }
    }

    private ShoppingCart toDomain(ShoppingCartJpaEntity entity) {
        List<CartItem> items = new ArrayList<>();
        for (CartItemJpaEntity row : entity.getItems()) {
            items.add(CartItem.restore(new CartItemId(row.getId()), new ProductId(row.getProductId()),
                    row.getProductName(), Money.of(row.getUnitPrice(), Currency.valueOf(row.getCurrency())),
                    row.getQuantity()));
        }
        return ShoppingCart.restore(new CartId(entity.getId()), new CustomerId(entity.getCustomerId()),
                CartStatus.valueOf(entity.getStatus()), entity.getCheckedOutOrderId(),
                entity.getCurrency() == null ? null : Currency.valueOf(entity.getCurrency()),
                items, entity.getCreatedAt(), entity.getUpdatedAt(), entity.getVersion());
    }
}
