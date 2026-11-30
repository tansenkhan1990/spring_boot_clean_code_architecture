package com.example.ecommerce.order.api;

import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderView(
        UUID orderId,
        UUID customerId,
        String status,
        Money total,
        UUID paymentId,
        Instant placedAt,
        Instant paidAt,
        Instant cancelledAt,
        String cancelReason,
        long version,
        List<Line> lines) {

    public OrderView {
        lines = List.copyOf(lines);
    }

    public record Line(UUID productId, String productName, Money unitPrice, int quantity, Money lineTotal) {
    }
}
