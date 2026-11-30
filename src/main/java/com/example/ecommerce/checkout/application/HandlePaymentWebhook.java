package com.example.ecommerce.checkout.application;

import com.example.ecommerce.cart.api.CartOperations;
import com.example.ecommerce.inventory.api.StockService;
import com.example.ecommerce.order.api.OrderLifecycle;
import com.example.ecommerce.payment.api.PaymentOperations;
import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.InboxStore;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Instant;
import java.util.Optional;

/**
 * Applies a verified provider webhook exactly once. The inbox row, the payment transition, the
 * order transition, the stock transition and the outbox rows all commit in one transaction; the
 * HTTP handler returns 200 even for duplicates so the provider stops retrying.
 */
public final class HandlePaymentWebhook {

    private static final String CONSUMER = "payment-webhook";

    private final PaymentWebhookVerifier verifier;
    private final PaymentOperations payments;
    private final OrderLifecycle orders;
    private final StockService stock;
    private final CartOperations carts;
    private final InboxStore inbox;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public HandlePaymentWebhook(PaymentWebhookVerifier verifier, PaymentOperations payments,
                                OrderLifecycle orders, StockService stock, CartOperations carts,
                                InboxStore inbox, UnitOfWork unitOfWork, Clock clock) {
        this.verifier = verifier;
        this.payments = payments;
        this.orders = orders;
        this.stock = stock;
        this.carts = carts;
        this.inbox = inbox;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public UseCaseResult<Void> execute(String provider, String rawBody, String signatureHeader,
                                       PaymentWebhookVerifier.WebhookHeaders headers) {
        final PaymentWebhookVerifier.VerifiedWebhook webhook;
        try {
            webhook = verifier.verify(provider, rawBody, signatureHeader, headers);
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }

        Instant now = clock.now();
        try {
            return unitOfWork.inTransaction(() -> {
                boolean firstDelivery = inbox.recordIfNew(CONSUMER, webhook.eventId(),
                        "payment.webhook." + webhook.kind().name().toLowerCase(), now);
                if (!firstDelivery) {
                    return UseCaseResult.<Void>ok(null);
                }
                Optional<PaymentView> found =
                        payments.findByProviderReference(webhook.provider(), webhook.providerReference());
                if (found.isEmpty()) {
                    // Unknown reference: acknowledge but never create state from an unmatched webhook.
                    return UseCaseResult.<Void>ok(null);
                }
                PaymentView payment = found.get();
                applyOutcome(payment, webhook.kind(), now);
                return UseCaseResult.<Void>ok(null);
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    private void applyOutcome(PaymentView payment, PaymentWebhookVerifier.VerifiedWebhook.Kind kind, Instant now) {
        java.util.UUID orderId = payment.orderId();
        CustomerId customerId = new CustomerId(payment.customerId());
        if (kind == PaymentWebhookVerifier.VerifiedWebhook.Kind.APPROVED) {
            payments.confirmApproved(payment.paymentId(), payment.providerReference(), now);
            orders.markPaid(orderId, now);
            stock.commit(orderId, now);
        } else {
            payments.confirmDeclined(payment.paymentId(), "PROVIDER_DECLINED", now);
            orders.cancel(orderId, "PAYMENT_DECLINED", now);
            stock.release(orderId, now);
            carts.reactivate(customerId);
        }
    }
}
