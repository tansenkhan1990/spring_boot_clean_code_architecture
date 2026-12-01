package com.example.ecommerce.payment.application;

import com.example.ecommerce.payment.api.AuthorizationOutcome;
import com.example.ecommerce.payment.application.port.PaymentGateway;
import com.example.ecommerce.payment.application.port.PaymentRepository;
import com.example.ecommerce.payment.domain.AttemptOutcome;
import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.UUID;

/**
 * Runs one provider authorization: record the attempt, call the provider outside any transaction,
 * then record the outcome. The final state transition is left to the caller's transaction.
 */
final class AuthorizePayment {

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;

    AuthorizePayment(PaymentRepository payments, PaymentGateway gateway, UnitOfWork unitOfWork,
                     IdGenerator idGenerator) {
        this.payments = payments;
        this.gateway = gateway;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
    }

    AuthorizationOutcome execute(UUID paymentId, Instant now) {
        int attemptNumber = unitOfWork.inTransaction(() -> {
            Payment payment = requireForUpdate(paymentId);
            int number = payment.startAttempt(idGenerator.nextId(), now);
            payments.save(payment);
            return number;
        });

        Payment payment = unitOfWork.inReadOnlyTransaction(() -> requirePayment(paymentId));
        PaymentGateway.AuthorizationResult result = gateway.authorize(new PaymentGateway.AuthorizationRequest(
                paymentId, payment.amount(), payment.id() + ":" + attemptNumber));

        unitOfWork.runInTransaction(() -> {
            Payment locked = requireForUpdate(paymentId);
            switch (result) {
                case PaymentGateway.AuthorizationResult.Approved approved -> {
                    locked.completeAttempt(attemptNumber, AttemptOutcome.SUCCEEDED, approved.providerReference(),
                            null, now);
                    locked.attachProviderReference(approved.providerReference());
                }
                case PaymentGateway.AuthorizationResult.Declined declined ->
                        locked.completeAttempt(attemptNumber, AttemptOutcome.DECLINED, null,
                                declined.declineCode(), now);
                case PaymentGateway.AuthorizationResult.Ambiguous ambiguous -> {
                    locked.completeAttempt(attemptNumber, AttemptOutcome.UNKNOWN, ambiguous.providerReference(),
                            ambiguous.reason(), now);
                    // Record the reference even though the outcome is unknown: without it the
                    // payment can never be reconciled and the money state stays unsettled forever.
                    if (ambiguous.providerReference() != null) {
                        locked.attachProviderReference(ambiguous.providerReference());
                    }
                }
                case PaymentGateway.AuthorizationResult.ProviderError error ->
                        locked.completeAttempt(attemptNumber, AttemptOutcome.ERROR, null, error.reason(), now);
            }
            payments.save(locked);
        });

        return switch (result) {
            case PaymentGateway.AuthorizationResult.Approved approved ->
                    AuthorizationOutcome.approved(approved.providerReference());
            case PaymentGateway.AuthorizationResult.Declined declined ->
                    AuthorizationOutcome.declined(declined.declineCode());
            case PaymentGateway.AuthorizationResult.Ambiguous ambiguous ->
                    AuthorizationOutcome.ambiguous(ambiguous.reason());
            case PaymentGateway.AuthorizationResult.ProviderError error ->
                    AuthorizationOutcome.error(error.reason());
        };
    }

    private Payment requirePayment(UUID paymentId) {
        return payments.findById(new PaymentId(paymentId))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PAYMENT_NOT_FOUND, "payment not found"));
    }

    private Payment requireForUpdate(UUID paymentId) {
        return payments.findByIdForUpdate(new PaymentId(paymentId))
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PAYMENT_NOT_FOUND, "payment not found"));
    }
}
