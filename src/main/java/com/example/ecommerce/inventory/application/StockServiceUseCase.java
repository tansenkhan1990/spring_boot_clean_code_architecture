package com.example.ecommerce.inventory.application;

import com.example.ecommerce.inventory.api.ReservationLine;
import com.example.ecommerce.inventory.api.StockService;
import com.example.ecommerce.inventory.application.port.InventoryRepository;
import com.example.ecommerce.inventory.application.port.ReservationRepository;
import com.example.ecommerce.inventory.domain.InventoryItem;
import com.example.ecommerce.inventory.domain.StockReservation;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.InvariantViolation;
import com.example.ecommerce.shared.domain.id.InventoryId;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.shared.domain.id.ReservationId;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Inventory use case shared by checkout, order cancellation and the expiry worker. Every state
 * change is applied to the item and the reservation inside one transaction, and item rows are
 * always locked in a deterministic order.
 */
public final class StockServiceUseCase implements StockService {

    private final InventoryRepository inventory;
    private final ReservationRepository reservations;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final Duration reservationTtl;

    public StockServiceUseCase(InventoryRepository inventory, ReservationRepository reservations,
                               UnitOfWork unitOfWork, IdGenerator idGenerator, Clock clock,
                               Duration reservationTtl) {
        this.inventory = inventory;
        this.reservations = reservations;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
        this.clock = clock;
        this.reservationTtl = reservationTtl;
    }

    @Override
    public void reserve(UUID orderId, List<ReservationLine> lines, Instant now) {
        if (lines.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "reservation must contain at least one line");
        }
        Map<ProductId, Integer> byProduct = mergeLines(lines);
        unitOfWork.runInTransaction(() -> {
            List<InventoryItem> items = lockItemsInOrder(byProduct.keySet());
            if (items.size() != byProduct.size()) {
                throw new BusinessRuleViolation(ErrorCode.INVENTORY_NOT_FOUND, "missing inventory for one or more products");
            }
            for (InventoryItem item : items) {
                int quantity = byProduct.get(item.productId());
                item.reserve(quantity, now);
                inventory.save(item);
                reservations.save(StockReservation.create(new ReservationId(idGenerator.nextId()), orderId,
                        item.productId(), quantity, now.plus(reservationTtl), now));
            }
        });
    }

    @Override
    public void release(UUID orderId, Instant now) {
        unitOfWork.runInTransaction(() -> applyToActiveReservations(orderId, now,
                ReservationAction.RELEASE, "ORDER_CANCELLED"));
    }

    @Override
    public void commit(UUID orderId, Instant now) {
        unitOfWork.runInTransaction(() -> applyToActiveReservations(orderId, now,
                ReservationAction.COMMIT, null));
    }

    @Override
    public void addStock(ProductId productId, int quantity, Instant now) {
        unitOfWork.runInTransaction(() -> {
            InventoryItem item = inventory.findByProductId(productId)
                    .map(existing -> {
                        existing.addStock(quantity, now);
                        return existing;
                    })
                    .orElseGet(() -> InventoryItem.receive(new InventoryId(idGenerator.nextId()), productId,
                            quantity, now));
            inventory.save(item);
        });
    }

    @Override
    public int available(ProductId productId) {
        return unitOfWork.inReadOnlyTransaction(() -> inventory.findByProductId(productId)
                .map(InventoryItem::available)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.INVENTORY_NOT_FOUND, "inventory not found")));
    }

    private enum ReservationAction { RELEASE, COMMIT }

    private void applyToActiveReservations(UUID orderId, Instant now, ReservationAction action, String reason) {
        List<StockReservation> orderReservations = reservations.findByOrderIdForUpdate(orderId);
        if (orderReservations.isEmpty()) {
            return;
        }
        List<ProductId> productIds = orderReservations.stream().map(StockReservation::productId).distinct().toList();
        Map<ProductId, InventoryItem> items = new LinkedHashMap<>();
        for (InventoryItem item : lockItemsInOrder(productIds)) {
            items.put(item.productId(), item);
        }
        for (StockReservation reservation : orderReservations) {
            if (!reservation.isActive()) {
                continue;
            }
            InventoryItem item = items.get(reservation.productId());
            if (item == null) {
                throw new InvariantViolation("no inventory row for reserved product " + reservation.productId().value());
            }
            if (action == ReservationAction.RELEASE) {
                item.release(reservation.quantity(), now);
                reservation.release(now, reason == null ? "RELEASED" : reason);
            } else {
                item.commit(reservation.quantity(), now);
                reservation.commit(now);
            }
            inventory.save(item);
            reservations.save(reservation);
        }
    }

    private List<InventoryItem> lockItemsInOrder(java.util.Collection<ProductId> productIds) {
        List<ProductId> ordered = productIds.stream()
                .sorted(Comparator.comparing(productId -> productId.value().toString()))
                .toList();
        return inventory.findByProductIdsForUpdate(ordered);
    }

    private Map<ProductId, Integer> mergeLines(List<ReservationLine> lines) {
        Map<ProductId, Integer> merged = new LinkedHashMap<>();
        for (ReservationLine line : lines) {
            if (line.quantity() <= 0) {
                throw new BusinessRuleViolation(ErrorCode.INVALID_QUANTITY, "reservation quantity must be positive");
            }
            merged.merge(line.productId(), line.quantity(), Integer::sum);
        }
        return merged;
    }
}
