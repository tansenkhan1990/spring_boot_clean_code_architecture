package com.example.ecommerce.inventory.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record InventoryReservationCommitted(UUID reservationId, UUID orderId, UUID productId, int quantity,
                                            Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "inventory.reservation.committed.v1";
    }

    @Override
    public String aggregateType() {
        return "stock-reservation";
    }

    @Override
    public UUID aggregateId() {
        return reservationId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("reservationId", reservationId.toString(), "orderId", orderId.toString(),
                "productId", productId.toString(), "quantity", quantity);
    }
}
