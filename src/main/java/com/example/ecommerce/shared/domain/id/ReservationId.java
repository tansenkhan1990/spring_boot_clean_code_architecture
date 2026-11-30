package com.example.ecommerce.shared.domain.id;

import java.util.UUID;

public record ReservationId(UUID value) implements TypedId {
    public ReservationId {
        TypedId.require(value, "Reservation");
    }
}
