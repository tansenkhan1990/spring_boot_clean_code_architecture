package com.example.ecommerce.payment.infrastructure.persistence;

import com.example.ecommerce.payment.application.port.PaymentRepository;
import com.example.ecommerce.payment.domain.AttemptOutcome;
import com.example.ecommerce.payment.domain.Payment;
import com.example.ecommerce.payment.domain.PaymentAttempt;
import com.example.ecommerce.payment.domain.PaymentStatus;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;
import org.springframework.data.domain.PageRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Payment persistence. Attempts are append-only audit rows: the adapter rewrites the row that
 * matches the attempt number instead of appending a duplicate, which keeps the unique constraint
 * on (payment_id, attempt_number) satisfied.
 */
public final class PaymentPersistenceAdapter implements PaymentRepository {

    private final PaymentJpaRepository repository;
    private final OutboxStore outbox;

    public PaymentPersistenceAdapter(PaymentJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(Payment payment) {
        PaymentJpaEntity entity = repository.findById(payment.id().value()).orElseGet(PaymentJpaEntity::new);
        entity.setId(payment.id().value());
        entity.setOrderId(payment.orderId());
        entity.setCustomerId(payment.customerId().value());
        entity.setAmount(payment.amount().amount());
        entity.setCurrency(payment.amount().currency().name());
        entity.setStatus(payment.status().name());
        entity.setProvider(payment.provider());
        entity.setProviderReference(payment.providerReference().orElse(null));
        entity.setIdempotencyKey(payment.idempotencyKey());
        entity.setCreatedAt(payment.createdAt());
        entity.setUpdatedAt(payment.updatedAt());
        syncAttempts(entity, payment);
        repository.save(entity);
        payment.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<Payment> findById(PaymentId paymentId) {
        return repository.findById(paymentId.value()).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByIdForUpdate(PaymentId paymentId) {
        return repository.findByIdForUpdate(paymentId.value()).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByProviderReference(String provider, String providerReference) {
        return repository.findByProviderAndProviderReference(provider, providerReference).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByOrderId(java.util.UUID orderId) {
        return repository.findByOrderId(orderId).map(this::toDomain);
    }

    @Override
    public List<Payment> findUnresolved(java.time.Instant updatedBefore, int limit) {
        return repository.findUnresolved(updatedBefore, PageRequest.of(0, Math.max(1, limit))).stream()
                .map(this::toDomain)
                .toList();
    }

    private void syncAttempts(PaymentJpaEntity entity, Payment payment) {
        for (PaymentAttempt attempt : payment.attempts()) {
            PaymentAttemptJpaEntity row = entity.getAttempts().stream()
                    .filter(candidate -> candidate.getAttemptNumber() == attempt.attemptNumber())
                    .findFirst()
                    .orElseGet(() -> {
                        PaymentAttemptJpaEntity created = new PaymentAttemptJpaEntity();
                        created.setId(attempt.id());
                        created.setPayment(entity);
                        created.setAttemptNumber(attempt.attemptNumber());
                        entity.getAttempts().add(created);
                        return created;
                    });
            row.setOutcome(attempt.outcome() == null ? null : attempt.outcome().name());
            row.setProviderReference(attempt.providerReference());
            row.setFailureCode(attempt.failureCode());
            row.setStartedAt(attempt.startedAt());
            row.setFinishedAt(attempt.finishedAt());
        }
    }

    private Payment toDomain(PaymentJpaEntity entity) {
        Currency currency = Currency.valueOf(entity.getCurrency());
        List<PaymentAttempt> attempts = new ArrayList<>();
        for (PaymentAttemptJpaEntity row : entity.getAttempts()) {
            attempts.add(new PaymentAttempt(row.getId(), row.getAttemptNumber(),
                    row.getOutcome() == null ? null : AttemptOutcome.valueOf(row.getOutcome()),
                    row.getProviderReference(), row.getFailureCode(), row.getStartedAt(), row.getFinishedAt()));
        }
        return Payment.restore(new PaymentId(entity.getId()), entity.getOrderId(),
                new CustomerId(entity.getCustomerId()), Money.of(entity.getAmount(), currency),
                PaymentStatus.valueOf(entity.getStatus()), entity.getProvider(), entity.getProviderReference(),
                entity.getIdempotencyKey(), attempts, entity.getCreatedAt(), entity.getUpdatedAt(),
                entity.getVersion());
    }
}
