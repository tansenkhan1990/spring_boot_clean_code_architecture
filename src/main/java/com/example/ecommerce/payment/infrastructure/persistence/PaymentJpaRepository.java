package com.example.ecommerce.payment.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentJpaRepository extends JpaRepository<PaymentJpaEntity, UUID> {

    Optional<PaymentJpaEntity> findByProviderAndProviderReference(String provider, String providerReference);

    Optional<PaymentJpaEntity> findByOrderId(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentJpaEntity p where p.id = :id")
    Optional<PaymentJpaEntity> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Payments that are not in a final state and have not moved for a while. These are the
     * candidates for provider reconciliation.
     */
    @Query("""
            select p from PaymentJpaEntity p
            where p.status in ('PENDING', 'REQUIRES_RECONCILIATION') and p.updatedAt <= :updatedBefore
            order by p.updatedAt asc
            """)
    List<PaymentJpaEntity> findUnresolved(@Param("updatedBefore") Instant updatedBefore, Pageable pageable);
}
