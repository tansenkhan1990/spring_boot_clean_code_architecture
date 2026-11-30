package com.example.ecommerce.checkout.application;

import com.example.ecommerce.cart.api.CartOperations;
import com.example.ecommerce.inventory.api.StockService;
import com.example.ecommerce.order.api.OrderLifecycle;
import com.example.ecommerce.payment.api.PaymentOperations;
import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Resolves payments whose provider outcome was ambiguous. It never assumes failure: only a
 * provider-confirmed status moves money state. Each candidate is reconciled in its own transaction
 * so one bad payment cannot block the batch.
 */
public final class ReconcilePayments {

    private static final Duration MIN_AGE = Duration.ofMinutes(2);

    private final PaymentOperations payments;
    private final OrderLifecycle orders;
    private final StockService stock;
    private final CartOperations carts;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReconcilePayments(PaymentOperations payments, OrderLifecycle orders, StockService stock,
                             CartOperations carts, UnitOfWork unitOfWork, Clock clock) {
        this.payments = payments;
        this.orders = orders;
        this.stock = stock;
        this.carts = carts;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public int execute(int limit) {
        Instant now = clock.now();
        List<PaymentView> candidates = payments.unresolvedBefore(now.minus(MIN_AGE), limit);
        int resolved = 0;
        for (PaymentView candidate : candidates) {
            if (reconcileOne(candidate, now)) {
                resolved++;
            }
        }
        return resolved;
    }

    /**
     * Reconciles a single payment on demand, for the manual-confirmation endpoint.
     *
     * <p>This lives here rather than in the payment module because applying an outcome is a
     * cross-module effect: the payment, the order, the stock reservation and the cart must all move
     * together. Confirming only the payment would leave an order stuck in {@code PENDING_PAYMENT}
     * with stock reserved forever.</p>
     */
    public UseCaseResult<PaymentView> executeFor(UUID paymentId, CustomerId requester, boolean admin) {
        try {
            PaymentView payment = payments.require(paymentId);
            if (!admin && !payment.customerId().equals(requester.value())) {
                throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "payment belongs to another customer");
            }
            Instant now = clock.now();
            reconcileOne(payment, now);
            return UseCaseResult.ok(payments.require(paymentId));
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    private boolean reconcileOne(PaymentView payment, Instant now) {
        PaymentOperations.ReconciliationOutcome outcome = payments.reconcile(payment.paymentId(), now);
        if (outcome.kind() == PaymentOperations.ReconciliationOutcome.Kind.UNKNOWN) {
            return false;
        }
        try {
            unitOfWork.runInTransaction(() -> {
                if (outcome.kind() == PaymentOperations.ReconciliationOutcome.Kind.APPROVED) {
                    payments.confirmApproved(payment.paymentId(), outcome.providerReference(), now);
                    orders.markPaid(payment.orderId(), now);
                    stock.commit(payment.orderId(), now);
                } else {
                    payments.confirmDeclined(payment.paymentId(), outcome.declineCode(), now);
                    orders.cancel(payment.orderId(), "PAYMENT_DECLINED", now);
                    stock.release(payment.orderId(), now);
                    carts.reactivate(new CustomerId(payment.customerId()));
                }
            });
            return true;
        } catch (BusinessRuleViolation e) {
            // A paid or cancelled order cannot be re-transitioned: flag for a human instead.
            payments.markReconciliationRequired(payment.paymentId(),
                    "reconciliation.conflict:" + e.code(), now);
            return false;
        }
    }
}
