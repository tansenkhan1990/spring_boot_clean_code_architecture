package com.example.ecommerce.inventory.domain;

import com.example.ecommerce.inventory.domain.event.InventoryReservationCommitted;
import com.example.ecommerce.inventory.domain.event.InventoryReservationReleased;
import com.example.ecommerce.inventory.domain.event.InventoryStockReserved;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.shared.domain.id.ReservationId;

import java.time.Instant;
import java.util.UUID;

/**
 * A reservation of stock for one order line. Terminal transitions are idempotent for the same
 * target state and rejected otherwise, so duplicate producers cannot corrupt stock counts.
 */
public final class StockReservation extends AggregateRoot {

    private final ReservationId id;
    private final UUID orderId;
    private final ProductId productId;
    private final int quantity;
    private ReservationStatus status;
    private final Instant expiresAt;
    private final Instant createdAt;
    private Instant updatedAt;

    private StockReservation(ReservationId id, UUID orderId, ProductId productId, int quantity,
                             ReservationStatus status, Instant expiresAt, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
        this.status = status;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static StockReservation create(ReservationId id, UUID orderId, ProductId productId, int quantity,
                                          Instant expiresAt, Instant now) {
        if (quantity <= 0) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_QUANTITY, "reservation quantity must be positive");
        }
        StockReservation reservation = new StockReservation(id, orderId, productId, quantity,
                ReservationStatus.ACTIVE, expiresAt, now, now);
        reservation.record(new InventoryStockReserved(id.value(), orderId, productId.value(), quantity, now));
        return reservation;
    }

    public static StockReservation restore(ReservationId id, UUID orderId, ProductId productId, int quantity,
                                           ReservationStatus status, Instant expiresAt, Instant createdAt,
                                           Instant updatedAt) {
        return new StockReservation(id, orderId, productId, quantity, status, expiresAt, createdAt, updatedAt);
    }

    public void release(Instant now, String reason) {
        if (status == ReservationStatus.RELEASED) {
            return;
        }
        if (status != ReservationStatus.ACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.RESERVATION_NOT_ACTIVE,
                    "reservation is " + status + " and cannot be released");
        }
        this.status = ReservationStatus.RELEASED;
        this.updatedAt = now;
        record(new InventoryReservationReleased(id.value(), orderId, productId.value(), quantity, reason, now));
    }

    public void commit(Instant now) {
        if (status == ReservationStatus.COMMITTED) {
            return;
        }
        if (status != ReservationStatus.ACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.RESERVATION_NOT_ACTIVE,
                    "reservation is " + status + " and cannot be committed");
        }
        this.status = ReservationStatus.COMMITTED;
        this.updatedAt = now;
        record(new InventoryReservationCommitted(id.value(), orderId, productId.value(), quantity, now));
    }

    /** Expires only an overdue active reservation; used by the cleanup worker. */
    public void expire(Instant now) {
        if (status != ReservationStatus.ACTIVE) {
            return;
        }
        if (now.isBefore(expiresAt)) {
            throw new BusinessRuleViolation(ErrorCode.RESERVATION_NOT_ACTIVE, "reservation is not expired yet");
        }
        this.status = ReservationStatus.EXPIRED;
        this.updatedAt = now;
        record(new InventoryReservationReleased(id.value(), orderId, productId.value(), quantity, "EXPIRED", now));
    }

    public boolean isActive() {
        return status == ReservationStatus.ACTIVE;
    }

    public ReservationId id() {
        return id;
    }

    public UUID orderId() {
        return orderId;
    }

    public ProductId productId() {
        return productId;
    }

    public int quantity() {
        return quantity;
    }

    public ReservationStatus status() {
        return status;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
