package com.example.ecommerce.payment.application.usecase;

import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.payment.application.port.PaymentRepository;
import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.util.UUID;

public final class GetPayment {

    private final PaymentRepository payments;
    private final UnitOfWork unitOfWork;

    public GetPayment(PaymentRepository payments, UnitOfWork unitOfWork) {
        this.payments = payments;
        this.unitOfWork = unitOfWork;
    }

    public UseCaseResult<PaymentView> execute(UUID paymentId, CustomerId requester, boolean admin) {
        try {
            Payment payment = unitOfWork.inReadOnlyTransaction(() -> payments.findById(new PaymentId(paymentId))
                    .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PAYMENT_NOT_FOUND, "payment not found")));
            if (!admin && !payment.customerId().equals(requester)) {
                throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "payment belongs to another customer");
            }
            return UseCaseResult.ok(new PaymentView(payment.id().value(), payment.orderId(),
                    payment.customerId().value(), payment.amount(), payment.status().name(), payment.provider(),
                    payment.providerReference().orElse(null), payment.createdAt(), payment.updatedAt()));
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }
}
