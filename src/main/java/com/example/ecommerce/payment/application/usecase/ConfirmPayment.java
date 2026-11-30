package com.example.ecommerce.payment.application.usecase;

import com.example.ecommerce.payment.api.PaymentOperations;
import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.payment.application.port.PaymentRepository;
import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.UUID;

/**
 * Manual confirmation for simulator flows: asks the provider for the authoritative status and
 * applies it. It never assumes success, and it never moves money state on an ambiguous answer.
 *
 * <p>This lives in the application layer rather than the controller so the HTTP adapter only
 * validates, delegates and maps. The provider call happens outside any transaction; the resulting
 * transition is applied in its own transaction.</p>
 */
public final class ConfirmPayment {

    private final PaymentRepository payments;
    private final PaymentOperations paymentOperations;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ConfirmPayment(PaymentRepository payments, PaymentOperations paymentOperations, UnitOfWork unitOfWork,
                          Clock clock) {
        this.payments = payments;
        this.paymentOperations = paymentOperations;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public UseCaseResult<PaymentView> execute(UUID paymentId, CustomerId requester, boolean admin) {
        try {
            Payment payment = unitOfWork.inReadOnlyTransaction(() -> payments.findById(new PaymentId(paymentId))
                    .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PAYMENT_NOT_FOUND, "payment not found")));
            if (!admin && !payment.customerId().equals(requester)) {
                throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "payment belongs to another customer");
            }

            Instant now = clock.now();
            PaymentOperations.ReconciliationOutcome outcome = paymentOperations.reconcile(paymentId, now);
            switch (outcome.kind()) {
                case APPROVED -> paymentOperations.confirmApproved(paymentId, outcome.providerReference(), now);
                case DECLINED -> paymentOperations.confirmDeclined(paymentId, outcome.declineCode(), now);
                case UNKNOWN -> {
                    // Nothing authoritative to apply; the caller answers 202 and reconciliation retries.
                }
            }
            return UseCaseResult.ok(paymentOperations.require(paymentId));
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }
}
