package com.example.ecommerce.order.api;

import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The order module's published contract. Called by checkout inside its orchestration transactions. */
public interface OrderLifecycle {

    UUID createPending(UUID orderId, CustomerId customerId, PaymentId paymentId, List<OrderDraftLine> lines,
                       Instant now);

    void markPaid(UUID orderId, Instant now);

    void cancel(UUID orderId, String reason, Instant now);

    OrderView require(UUID orderId);
}
