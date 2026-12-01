package com.example.ecommerce.payment.api;

import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * The payment module's published contract. {@code authorize} performs the external call and must
 * be invoked outside any transaction; it records the attempt but leaves the final decision to the
 * caller's second transaction.
 */
public interface PaymentOperations {

    PaymentView createPending(UUID paymentId, UUID orderId, CustomerId customerId, Money amount,
                              String idempotencyKey, Instant now);

    AuthorizationOutcome authorize(UUID paymentId, Instant now);

    void confirmApproved(UUID paymentId, String providerReference, Instant now);

    void confirmDeclined(UUID paymentId, String failureCode, Instant now);

    void markReconciliationRequired(UUID paymentId, String reason, Instant now);

    PaymentView require(UUID paymentId);

    /** Reads a payment and enforces that the caller owns it (or is an admin). */
    PaymentView requireForCustomer(UUID paymentId, CustomerId requester, boolean admin);

    Optional<PaymentView> findByProviderReference(String provider, String providerReference);

    Optional<PaymentView> findByOrderId(UUID orderId);

    /** Payments that have not reached a final state and are old enough to be reconciled. */
    java.util.List<PaymentView> unresolvedBefore(Instant updatedBefore, int limit);

    /** Queries the provider about an unresolved payment; the caller applies the resulting transition. */
    ReconciliationOutcome reconcile(UUID paymentId, Instant now);

    record ReconciliationOutcome(Kind kind, String providerReference, String declineCode, String reason) {

        public enum Kind {
            APPROVED,
            DECLINED,
            UNKNOWN
        }
    }
}
