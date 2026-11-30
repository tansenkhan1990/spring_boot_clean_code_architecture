package com.example.ecommerce.inventory.infrastructure.persistence;

import com.example.ecommerce.inventory.application.port.ReservationRepository;
import com.example.ecommerce.inventory.domain.ReservationStatus;
import com.example.ecommerce.inventory.domain.StockReservation;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.shared.domain.id.ReservationId;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class ReservationPersistenceAdapter implements ReservationRepository {

    private final StockReservationJpaRepository repository;
    private final OutboxStore outbox;

    public ReservationPersistenceAdapter(StockReservationJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(StockReservation reservation) {
        StockReservationJpaEntity entity = repository.findById(reservation.id().value())
                .orElseGet(StockReservationJpaEntity::new);
        entity.setId(reservation.id().value());
        entity.setOrderId(reservation.orderId());
        entity.setProductId(reservation.productId().value());
        entity.setQuantity(reservation.quantity());
        entity.setStatus(reservation.status().name());
        entity.setExpiresAt(reservation.expiresAt());
        entity.setCreatedAt(reservation.createdAt());
        entity.setUpdatedAt(reservation.updatedAt());
        repository.save(entity);
        reservation.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<StockReservation> findById(UUID reservationId) {
        return repository.findById(reservationId).map(this::toDomain);
    }

    @Override
    public List<StockReservation> findByOrderId(UUID orderId) {
        return repository.findByOrderId(orderId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<StockReservation> findByOrderIdForUpdate(UUID orderId) {
        return repository.findByOrderIdForUpdate(orderId).stream().map(this::toDomain).toList();
    }

    @Override
    public List<StockReservation> findExpiredActive(Instant now, int limit) {
        return repository.findExpiredActive(now, PageRequest.of(0, Math.max(1, limit))).stream()
                .map(this::toDomain)
                .toList();
    }

    private StockReservation toDomain(StockReservationJpaEntity entity) {
        return StockReservation.restore(new ReservationId(entity.getId()), entity.getOrderId(),
                new ProductId(entity.getProductId()), entity.getQuantity(),
                ReservationStatus.valueOf(entity.getStatus()), entity.getExpiresAt(), entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
