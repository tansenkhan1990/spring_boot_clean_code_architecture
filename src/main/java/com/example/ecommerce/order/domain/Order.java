package com.example.ecommerce.order.domain;

import com.example.ecommerce.order.domain.event.OrderCancelled;
import com.example.ecommerce.order.domain.event.OrderCreated;
import com.example.ecommerce.order.domain.event.OrderPaid;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.InvariantViolation;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.OrderId;
import com.example.ecommerce.shared.domain.id.OrderItemId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public final class Order extends AggregateRoot {

    private final OrderId id;
    private final CustomerId customerId;
    private OrderStatus status;
    private final Currency currency;
    private final Money total;
    private final List<OrderItem> items;
    private Optional<PaymentId> paymentId;
    private final Instant placedAt;
    private Instant paidAt;
    private Instant cancelledAt;
    private String cancelReason;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    private Order(OrderId id, CustomerId customerId, OrderStatus status, Currency currency, Money total,
                  List<OrderItem> items, PaymentId paymentId, Instant placedAt, Instant paidAt,
                  Instant cancelledAt, String cancelReason, Instant createdAt, Instant updatedAt, long version) {
        this.id = id;
        this.customerId = customerId;
        this.status = status;
        this.currency = currency;
        this.total = total;
        this.items = new ArrayList<>(items);
        this.paymentId = Optional.ofNullable(paymentId);
        this.placedAt = placedAt;
        this.paidAt = paidAt;
        this.cancelledAt = cancelledAt;
        this.cancelReason = cancelReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static Order placePending(OrderId id, CustomerId customerId, PaymentId paymentId,
                                     List<OrderItem> items, Instant now) {
        if (items.isEmpty()) {
            throw new InvariantViolation("order must contain at least one item");
        }
        Currency currency = items.getFirst().unitPrice().currency();
        Money total = Money.zero(currency);
        for (OrderItem item : items) {
            if (item.unitPrice().currency() != currency) {
                throw new BusinessRuleViolation(ErrorCode.CURRENCY_MISMATCH, "order items must share one currency");
            }
            total = total.plus(item.lineTotal());
        }
        Order order = new Order(id, customerId, OrderStatus.PENDING_PAYMENT, currency, total, items,
                paymentId, now, null, null, null, now, now, 0L);
        order.record(new OrderCreated(id.value(), customerId.value(), paymentId.value(),
                total.amount().toPlainString(), currency.name(), now));
        return order;
    }

    public static Order restore(OrderId id, CustomerId customerId, OrderStatus status, Currency currency,
                                Money total, List<OrderItem> items, PaymentId paymentId, Instant placedAt,
                                Instant paidAt, Instant cancelledAt, String cancelReason, Instant createdAt,
                                Instant updatedAt, long version) {
        return new Order(id, customerId, status, currency, total, items, paymentId, placedAt, paidAt,
                cancelledAt, cancelReason, createdAt, updatedAt, version);
    }

    public void attachPayment(PaymentId paymentId) {
        this.paymentId = Optional.of(paymentId);
    }

    public void markPaid(Instant now) {
        if (status == OrderStatus.PAID) {
            return;
        }
        if (status == OrderStatus.CANCELLED) {
            throw new BusinessRuleViolation(ErrorCode.ORDER_CANCELLED, "cancelled order cannot be paid");
        }
        if (status != OrderStatus.PENDING_PAYMENT) {
            throw new BusinessRuleViolation(ErrorCode.ORDER_ALREADY_PAID,
                    "order cannot be paid from status " + status);
        }
        this.status = OrderStatus.PAID;
        this.paidAt = now;
        this.updatedAt = now;
        record(new OrderPaid(id.value(), customerId.value(),
                paymentId.map(p -> p.value().toString()).orElse(null), now));
    }

    public void markPaymentFailed(Instant now) {
        if (status != OrderStatus.PENDING_PAYMENT) {
            return;
        }
        this.status = OrderStatus.PAYMENT_FAILED;
        this.updatedAt = now;
    }

    /** Cancellation is idempotent for an already-cancelled order and rejected for a paid one. */
    public void cancel(String reason, Instant now) {
        if (status == OrderStatus.CANCELLED) {
            return;
        }
        if (status == OrderStatus.PAID) {
            throw new BusinessRuleViolation(ErrorCode.ORDER_ALREADY_PAID, "paid order cannot be cancelled");
        }
        this.status = OrderStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelReason = reason == null ? "CANCELLED" : reason;
        this.updatedAt = now;
        record(new OrderCancelled(id.value(), customerId.value(), this.cancelReason, now));
    }

    public void ensureOwnedBy(CustomerId requester, boolean admin) {
        if (!admin && !customerId.equals(requester)) {
            throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "order belongs to another customer");
        }
    }

    public OrderId id() {
        return id;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public OrderStatus status() {
        return status;
    }

    public Currency currency() {
        return currency;
    }

    public Money total() {
        return total;
    }

    public List<OrderItem> items() {
        return Collections.unmodifiableList(items);
    }

    public Optional<PaymentId> paymentId() {
        return paymentId;
    }

    public Instant placedAt() {
        return placedAt;
    }

    public Instant paidAt() {
        return paidAt;
    }

    public Instant cancelledAt() {
        return cancelledAt;
    }

    public String cancelReason() {
        return cancelReason;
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

    public OrderItem item(OrderItemId itemId) {
        return items.stream().filter(item -> item.id().equals(itemId)).findFirst()
                .orElseThrow(() -> new InvariantViolation("order item not found"));
    }
}
