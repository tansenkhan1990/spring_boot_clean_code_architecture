package com.example.ecommerce.order.infrastructure.persistence;

import com.example.ecommerce.order.application.port.OrderRepository;
import com.example.ecommerce.order.domain.Order;
import com.example.ecommerce.order.domain.OrderItem;
import com.example.ecommerce.order.domain.OrderStatus;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.OrderId;
import com.example.ecommerce.shared.domain.id.OrderItemId;
import com.example.ecommerce.shared.domain.id.PaymentId;
import com.example.ecommerce.shared.domain.id.ProductId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Order persistence. Order lines are immutable after placement, so they are written once and only
 * re-read afterwards; the header carries the mutable state machine fields.
 */
public final class OrderPersistenceAdapter implements OrderRepository {

    private final OrderJpaRepository repository;
    private final OutboxStore outbox;

    public OrderPersistenceAdapter(OrderJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(Order order) {
        OrderJpaEntity entity = repository.findById(order.id().value()).orElseGet(OrderJpaEntity::new);
        entity.setId(order.id().value());
        entity.setCustomerId(order.customerId().value());
        entity.setStatus(order.status().name());
        entity.setCurrency(order.currency().name());
        entity.setTotalAmount(order.total().amount());
        entity.setPaymentId(order.paymentId().map(id -> id.value()).orElse(null));
        entity.setPlacedAt(order.placedAt());
        entity.setPaidAt(order.paidAt());
        entity.setCancelledAt(order.cancelledAt());
        entity.setCancelReason(order.cancelReason());
        entity.setCreatedAt(order.createdAt());
        entity.setUpdatedAt(order.updatedAt());
        if (entity.getItems().isEmpty()) {
            for (OrderItem item : order.items()) {
                OrderItemJpaEntity row = new OrderItemJpaEntity();
                row.setId(item.id().value());
                row.setOrder(entity);
                row.setProductId(item.productId().value());
                row.setProductName(item.productName());
                row.setUnitPrice(item.unitPrice().amount());
                row.setQuantity(item.quantity());
                row.setLineTotal(item.lineTotal().amount());
                entity.getItems().add(row);
            }
        }
        repository.save(entity);
        order.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<Order> findById(OrderId orderId) {
        return repository.findById(orderId.value()).map(this::toDomain);
    }

    @Override
    public Optional<Order> findByIdForUpdate(OrderId orderId) {
        return repository.findByIdForUpdate(orderId.value()).map(this::toDomain);
    }

    @Override
    public PageResult<Order> findPageByCustomer(CustomerId customerId, int page, int size) {
        Page<OrderJpaEntity> result = repository.findByCustomerIdOrderByPlacedAtDesc(customerId.value(),
                PageRequest.of(page, size));
        List<Order> content = new ArrayList<>();
        for (OrderJpaEntity entity : result.getContent()) {
            content.add(toDomain(entity));
        }
        return new PageResult<>(content, page, size, result.getTotalElements());
    }

    private Order toDomain(OrderJpaEntity entity) {
        Currency currency = Currency.valueOf(entity.getCurrency());
        List<OrderItem> items = new ArrayList<>();
        for (OrderItemJpaEntity row : entity.getItems()) {
            items.add(new OrderItem(new OrderItemId(row.getId()), new ProductId(row.getProductId()),
                    row.getProductName(), Money.of(row.getUnitPrice(), currency), row.getQuantity()));
        }
        return Order.restore(new OrderId(entity.getId()), new CustomerId(entity.getCustomerId()),
                OrderStatus.valueOf(entity.getStatus()), currency,
                Money.of(entity.getTotalAmount(), currency), items,
                entity.getPaymentId() == null ? null : new PaymentId(entity.getPaymentId()),
                entity.getPlacedAt(), entity.getPaidAt(), entity.getCancelledAt(), entity.getCancelReason(),
                entity.getCreatedAt(), entity.getUpdatedAt(), entity.getVersion());
    }
}
