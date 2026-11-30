package com.example.ecommerce.order.application.usecase;

import com.example.ecommerce.order.api.OrderView;
import com.example.ecommerce.order.application.port.OrderRepository;
import com.example.ecommerce.order.domain.Order;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.OrderId;

import java.util.UUID;

public final class GetOrder {

    private final OrderRepository orders;
    private final UnitOfWork unitOfWork;

    public GetOrder(OrderRepository orders, UnitOfWork unitOfWork) {
        this.orders = orders;
        this.unitOfWork = unitOfWork;
    }

    public UseCaseResult<OrderView> execute(UUID orderId, CustomerId requester, boolean admin) {
        try {
            Order order = unitOfWork.inReadOnlyTransaction(() -> orders.findById(new OrderId(orderId))
                    .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.ORDER_NOT_FOUND, "order not found")));
            order.ensureOwnedBy(requester, admin);
            return UseCaseResult.ok(OrderLifecycleViewMapper.toView(order));
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    /** Keeps the view mapping in one place without exposing the aggregate. */
    static final class OrderLifecycleViewMapper {
        private OrderLifecycleViewMapper() {
        }

        static OrderView toView(Order order) {
            return new OrderView(order.id().value(), order.customerId().value(), order.status().name(),
                    order.total(), order.paymentId().map(p -> p.value()).orElse(null), order.placedAt(),
                    order.paidAt(), order.cancelledAt(), order.cancelReason(), order.version(),
                    order.items().stream()
                            .map(item -> new OrderView.Line(item.productId().value(), item.productName(),
                                    item.unitPrice(), item.quantity(), item.lineTotal()))
                            .toList());
        }
    }
}
