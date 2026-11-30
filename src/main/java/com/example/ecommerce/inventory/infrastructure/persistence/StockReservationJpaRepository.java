package com.example.ecommerce.inventory.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface StockReservationJpaRepository extends JpaRepository<StockReservationJpaEntity, UUID> {

    List<StockReservationJpaEntity> findByOrderId(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from StockReservationJpaEntity r where r.orderId = :orderId order by r.productId asc")
    List<StockReservationJpaEntity> findByOrderIdForUpdate(@Param("orderId") UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r from StockReservationJpaEntity r
            where r.status = 'ACTIVE' and r.expiresAt <= :now
            order by r.expiresAt asc
            """)
    List<StockReservationJpaEntity> findExpiredActive(@Param("now") Instant now, Pageable pageable);
}
