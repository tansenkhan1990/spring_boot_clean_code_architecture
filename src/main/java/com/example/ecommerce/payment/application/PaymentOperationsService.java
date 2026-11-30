package com.example.ecommerce.payment.application;

import com.example.ecommerce.payment.api.AuthorizationOutcome;
import com.example.ecommerce.payment.api.PaymentOperations;
import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.payment.application.port.PaymentGateway;
import com.example.ecommerce.payment.application.port.PaymentRepository;
import com.example.ecommerce.payment.domain.AttemptOutcome;
import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class PaymentOperationsService implements PaymentOperations {

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;
    private final String providerName;

    public PaymentOperationsService(PaymentRepository payments, PaymentGateway gateway, UnitOfWork unitOfWork,
                                    IdGenerator idGenerator, String providerName) {
        this.payments = payments;
        this.gateway = gateway;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
        this.providerName = providerName;
    }

    @Override
    public PaymentView createPending(UUID paymentIdValue, UUID orderId, CustomerId customerId, Money amount,
                                     String idempotencyKey, Instant now) {
        PaymentId paymentId = new PaymentId(paymentIdValue);
        return unitOfWork.inTransaction(() -> {
            Payment payment = Payment.createPending(paymentId, orderId, customerId, amount, providerName,
                    idempotencyKey, now);
            payments.save(payment);
            return toView(payment);
        });
    }

    @Override
    public AuthorizationOutcome authorize(UUID paymentId, Instant now) {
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

    @Override
    public void confirmApproved(UUID paymentId, String providerReference, Instant now) {
        unitOfWork.runInTransaction(() -> {
            Payment payment = requireForUpdate(paymentId);
            payment.succeed(providerReference, now);
            payments.save(payment);
        });
    }

    @Override
    public void confirmDeclined(UUID paymentId, String failureCode, Instant now) {
        unitOfWork.runInTransaction(() -> {
            Payment payment = requireForUpdate(paymentId);
            payment.decline(failureCode, now);
            payments.save(payment);
        });
    }

    @Override
    public void markReconciliationRequired(UUID paymentId, String reason, Instant now) {
        unitOfWork.runInTransaction(() -> {
            Payment payment = requireForUpdate(paymentId);
            payment.requireReconciliation(reason, now);
            payments.save(payment);
        });
    }

    @Override
    public PaymentView require(UUID paymentId) {
        return unitOfWork.inReadOnlyTransaction(() -> toView(requirePayment(paymentId)));
    }

    @Override
    public Optional<PaymentView> findByProviderReference(String provider, String providerReference) {
        return unitOfWork.inReadOnlyTransaction(() ->
                payments.findByProviderReference(provider, providerReference).map(this::toView));
    }

    @Override
    public Optional<PaymentView> findByOrderId(UUID orderId) {
        return unitOfWork.inReadOnlyTransaction(() -> payments.findByOrderId(orderId).map(this::toView));
    }

    @Override
    public java.util.List<PaymentView> unresolvedBefore(Instant updatedBefore, int limit) {
        return unitOfWork.inReadOnlyTransaction(() -> payments.findUnresolved(updatedBefore, limit).stream()
                .map(this::toView)
                .toList());
    }

    @Override
    public ReconciliationOutcome reconcile(UUID paymentId, Instant now) {
        Payment payment = unitOfWork.inReadOnlyTransaction(() -> requirePayment(paymentId));
        Optional<String> reference = payment.providerReference();
        if (reference.isEmpty()) {
            return new ReconciliationOutcome(ReconciliationOutcome.Kind.UNKNOWN, null, null,
                    "provider reference is not recorded yet");
        }
        return switch (gateway.fetchStatus(reference.get())) {
            case PaymentGateway.ProviderStatus.Approved approved ->
                    new ReconciliationOutcome(ReconciliationOutcome.Kind.APPROVED, approved.providerReference(),
                            null, null);
            case PaymentGateway.ProviderStatus.Declined declined ->
                    new ReconciliationOutcome(ReconciliationOutcome.Kind.DECLINED, null,
                            declined.declineCode(), null);
            case PaymentGateway.ProviderStatus.NotFound _ ->
                    new ReconciliationOutcome(ReconciliationOutcome.Kind.DECLINED, null, "PROVIDER_NOT_FOUND",
                            "provider has no record of this payment");
            case PaymentGateway.ProviderStatus.Unknown unknown ->
                    new ReconciliationOutcome(ReconciliationOutcome.Kind.UNKNOWN, null, null, unknown.reason());
        };
    }

    PaymentView toView(Payment payment) {
        return PaymentView.from(payment);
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
