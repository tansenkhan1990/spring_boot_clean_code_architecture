package com.example.ecommerce.payment.domain;

import com.example.ecommerce.payment.domain.event.PaymentFailed;
import com.example.ecommerce.payment.domain.event.PaymentRequiresReconciliation;
import com.example.ecommerce.payment.domain.event.PaymentSucceeded;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.InvariantViolation;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Payment state machine. FAILED never becomes SUCCEEDED: a retry is a new payment, which is what
 * makes duplicate-charge prevention provable.
 */
public final class Payment extends AggregateRoot {

    private final PaymentId id;
    private final UUID orderId;
    private final CustomerId customerId;
    private final Money amount;
    private PaymentStatus status;
    private final String provider;
    private String providerReference;
    private final String idempotencyKey;
    private final List<PaymentAttempt> attempts;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    private Payment(PaymentId id, UUID orderId, CustomerId customerId, Money amount, PaymentStatus status,
                    String provider, String providerReference, String idempotencyKey,
                    List<PaymentAttempt> attempts, Instant createdAt, Instant updatedAt, long version) {
        this.id = id;
        this.orderId = orderId;
        this.customerId = customerId;
        this.amount = amount;
        this.status = status;
        this.provider = provider;
        this.providerReference = providerReference;
        this.idempotencyKey = idempotencyKey;
        this.attempts = new ArrayList<>(attempts);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.version = version;
    }

    public static Payment createPending(PaymentId id, UUID orderId, CustomerId customerId, Money amount,
                                        String provider, String idempotencyKey, Instant now) {
        if (!amount.isPositive()) {
            throw new InvariantViolation("payment amount must be positive");
        }
        return new Payment(id, orderId, customerId, amount, PaymentStatus.PENDING, provider, null,
                idempotencyKey, List.of(), now, now, 0L);
    }

    public static Payment restore(PaymentId id, UUID orderId, CustomerId customerId, Money amount,
                                  PaymentStatus status, String provider, String providerReference,
                                  String idempotencyKey, List<PaymentAttempt> attempts, Instant createdAt,
                                  Instant updatedAt, long version) {
        return new Payment(id, orderId, customerId, amount, status, provider, providerReference,
                idempotencyKey, attempts, createdAt, updatedAt, version);
    }

    /** Records the start of an attempt; the number is derived from history, never from a caller. */
    public int startAttempt(UUID attemptId, Instant now) {
        Objects.requireNonNull(attemptId, "attemptId");
        int next = attempts.size() + 1;
        attempts.add(new PaymentAttempt(attemptId, next, null, null, null, now, null));
        this.updatedAt = now;
        return next;
    }

    public void completeAttempt(int attemptNumber, AttemptOutcome outcome, String reference, String failureCode,
                                Instant now) {
        int index = attemptNumber - 1;
        if (index < 0 || index >= attempts.size()) {
            throw new InvariantViolation("unknown payment attempt " + attemptNumber);
        }
        PaymentAttempt existing = attempts.get(index);
        attempts.set(index, new PaymentAttempt(existing.id(), existing.attemptNumber(), outcome, reference,
                failureCode, existing.startedAt(), now));
        this.updatedAt = now;
    }

    public void succeed(String reference, Instant now) {
        if (status == PaymentStatus.SUCCEEDED) {
            return;
        }
        if (status == PaymentStatus.FAILED) {
            throw new BusinessRuleViolation(ErrorCode.PAYMENT_ALREADY_FINAL,
                    "failed payment cannot succeed; create a new payment attempt");
        }
        this.status = PaymentStatus.SUCCEEDED;
        this.providerReference = reference;
        this.updatedAt = now;
        record(new PaymentSucceeded(id.value(), orderId, amount.amount().toPlainString(),
                amount.currency().name(), reference, now));
    }

    public void decline(String failureCode, Instant now) {
        if (status == PaymentStatus.FAILED) {
            return;
        }
        if (status == PaymentStatus.SUCCEEDED) {
            throw new BusinessRuleViolation(ErrorCode.PAYMENT_ALREADY_FINAL, "succeeded payment cannot fail");
        }
        this.status = PaymentStatus.FAILED;
        this.updatedAt = now;
        record(new PaymentFailed(id.value(), orderId, failureCode, now));
    }

    public void requireReconciliation(String reason, Instant now) {
        if (status.isFinal()) {
            return;
        }
        this.status = PaymentStatus.REQUIRES_RECONCILIATION;
        this.updatedAt = now;
        record(new PaymentRequiresReconciliation(id.value(), orderId, reason, now));
    }

    public void attachProviderReference(String reference) {
        this.providerReference = reference;
    }

    public PaymentId id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public CustomerId customerId() {
        return customerId;
    }

    public Money amount() {
        return amount;
    }

    public PaymentStatus status() {
        return status;
    }

    public String provider() {
        return provider;
    }

    public Optional<String> providerReference() {
        return Optional.ofNullable(providerReference);
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public List<PaymentAttempt> attempts() {
        return Collections.unmodifiableList(attempts);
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
}
