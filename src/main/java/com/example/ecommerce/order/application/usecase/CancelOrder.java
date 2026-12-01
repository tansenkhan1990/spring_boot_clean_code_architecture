package com.example.ecommerce.order.application.usecase;

import com.example.ecommerce.inventory.api.StockService;
import com.example.ecommerce.order.api.OrderView;
import com.example.ecommerce.order.application.port.OrderRepository;
import com.example.ecommerce.order.domain.Order;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.OrderId;

import java.time.Instant;
import java.util.UUID;

/**
 * Cancels an unpaid order and releases its stock in one database transaction. A paid order is
 * rejected here: reversing a captured payment is a refund workflow, not a cancellation.
 */
public final class CancelOrder {

    private final OrderRepository orders;
    private final StockService stock;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public CancelOrder(OrderRepository orders, StockService stock, UnitOfWork unitOfWork, Clock clock) {
        this.orders = orders;
        this.stock = stock;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public UseCaseResult<OrderView> execute(UUID orderId, CustomerId requester, boolean admin) {
        try {
            Instant now = clock.now();
            // The cancellation and the stock release share one transaction: if release fails the
            // order must not stay cancelled with its reservation still active.
            return unitOfWork.inTransaction(() -> {
                Order loaded = orders.findByIdForUpdate(new OrderId(orderId))
                        .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.ORDER_NOT_FOUND, "order not found"));
                loaded.ensureOwnedBy(requester, admin);
                loaded.cancel("CUSTOMER_CANCELLED", now);
                orders.save(loaded);
                stock.release(orderId, now);
                return UseCaseResult.ok(GetOrder.OrderLifecycleViewMapper.toView(loaded));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }
}
