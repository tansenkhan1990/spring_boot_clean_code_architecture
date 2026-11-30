package com.example.ecommerce.inventory.application;

import com.example.ecommerce.inventory.application.port.InventoryRepository;
import com.example.ecommerce.inventory.application.port.ReservationRepository;
import com.example.ecommerce.inventory.domain.InventoryItem;
import com.example.ecommerce.inventory.domain.StockReservation;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Releases expired reservations. Runs in small batches, one transaction per batch, so a large
 * backlog cannot hold locks for long. The order/shipping state machine is notified through the
 * events recorded on the reservation aggregates.
 */
public final class ReleaseExpiredReservations {

    private final ReservationRepository reservations;
    private final InventoryRepository inventory;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReleaseExpiredReservations(ReservationRepository reservations, InventoryRepository inventory,
                                      UnitOfWork unitOfWork, Clock clock) {
        this.reservations = reservations;
        this.inventory = inventory;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public int execute(int batchSize) {
        Instant now = clock.now();
        return unitOfWork.inTransaction(() -> {
            List<StockReservation> expired = reservations.findExpiredActive(now, batchSize);
            if (expired.isEmpty()) {
                return 0;
            }
            Map<ProductId, InventoryItem> items = new LinkedHashMap<>();
            for (InventoryItem item : inventory.findByProductIdsForUpdate(
                    expired.stream().map(reservation -> reservation.productId()).distinct().toList())) {
                items.put(item.productId(), item);
            }
            int released = 0;
            for (StockReservation reservation : expired) {
                InventoryItem item = items.get(reservation.productId());
                if (item == null) {
                    continue;
                }
                item.release(reservation.quantity(), now);
                reservation.expire(now);
                inventory.save(item);
                reservations.save(reservation);
                released++;
            }
            return released;
        });
    }
}
