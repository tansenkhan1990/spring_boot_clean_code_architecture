package com.example.ecommerce.inventory.application.port;

import com.example.ecommerce.inventory.domain.StockReservation;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository {

    void save(StockReservation reservation);

    Optional<StockReservation> findById(UUID reservationId);

    List<StockReservation> findByOrderId(UUID orderId);

    List<StockReservation> findByOrderIdForUpdate(UUID orderId);

    List<StockReservation> findExpiredActive(Instant now, int limit);
}
