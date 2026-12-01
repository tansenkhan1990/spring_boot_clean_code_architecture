package com.example.ecommerce.order.infrastructure.web;

import com.example.ecommerce.shared.infrastructure.web.MoneyDto;
import com.example.ecommerce.order.api.OrderView;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID orderId,
        UUID customerId,
        String status,
        MoneyDto total,
        UUID paymentId,
        Instant placedAt,
        Instant paidAt,
        Instant cancelledAt,
        String cancelReason,
        long version,
        List<Line> lines) {

    public record Line(UUID productId, String productName, MoneyDto unitPrice, int quantity, MoneyDto lineTotal) {
    }

    public static OrderResponse from(OrderView order) {
        return new OrderResponse(order.orderId(), order.customerId(), order.status(), MoneyDto.from(order.total()),
                order.paymentId(), order.placedAt(), order.paidAt(), order.cancelledAt(), order.cancelReason(),
                order.version(),
                order.lines().stream()
                        .map(line -> new Line(line.productId(), line.productName(), MoneyDto.from(line.unitPrice()),
                                line.quantity(), MoneyDto.from(line.lineTotal())))
                        .toList());
    }
}
