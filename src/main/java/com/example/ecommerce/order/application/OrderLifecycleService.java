package com.example.ecommerce.order.application;

import com.example.ecommerce.order.api.OrderDraftLine;
import com.example.ecommerce.order.api.OrderLifecycle;
import com.example.ecommerce.order.api.OrderView;
import com.example.ecommerce.order.application.port.OrderRepository;
import com.example.ecommerce.order.domain.Order;
import com.example.ecommerce.order.domain.OrderItem;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.OrderId;
import com.example.ecommerce.shared.domain.id.OrderItemId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderLifecycleService implements OrderLifecycle {

    private final OrderRepository orders;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;

    public OrderLifecycleService(OrderRepository orders, UnitOfWork unitOfWork, IdGenerator idGenerator) {
        this.orders = orders;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
    }

    @Override
    public UUID createPending(UUID orderIdValue, CustomerId customerId, PaymentId paymentId,
                              List<OrderDraftLine> lines, Instant now) {
        OrderId orderId = new OrderId(orderIdValue);
        List<OrderItem> items = lines.stream()
                .map(line -> new OrderItem(new OrderItemId(idGenerator.nextId()), line.productId(),
                        line.productName(), line.unitPrice(), line.quantity()))
                .toList();
        unitOfWork.runInTransaction(() -> orders.save(Order.placePending(orderId, customerId, paymentId, items, now)));
        return orderId.value();
    }

    @Override
    public void markPaid(UUID orderId, Instant now) {
        unitOfWork.runInTransaction(() -> {
            Order order = requireForUpdate(orderId);
            order.markPaid(now);
            orders.save(order);
        });
    }

    @Override
    public void cancel(UUID orderId, String reason, Instant now) {
        unitOfWork.runInTransaction(() -> {
            Order order = requireForUpdate(orderId);
            order.cancel(reason, now);
            orders.save(order);
        });
    }

    @Override
    public OrderView require(UUID orderId) {
        return unitOfWork.inReadOnlyTransaction(() -> toView(requireOrder(orderId)));
    }

    private Order requireForUpdate(UUID orderId) {
        return orders.findByIdForUpdate(new OrderId(orderId))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.ORDER_NOT_FOUND, "order not found"));
    }

    private Order requireOrder(UUID orderId) {
        return orders.findById(new OrderId(orderId))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.ORDER_NOT_FOUND, "order not found"));
    }

    static OrderView toView(Order order) {
        return new OrderView(order.id().value(), order.customerId().value(), order.status().name(),
                order.total(), order.paymentId().map(PaymentId::value).orElse(null), order.placedAt(),
                order.paidAt(), order.cancelledAt(), order.cancelReason(), order.version(),
                order.items().stream()
                        .map(item -> new OrderView.Line(item.productId().value(), item.productName(),
                                item.unitPrice(), item.quantity(), item.lineTotal()))
                        .toList());
    }
}
