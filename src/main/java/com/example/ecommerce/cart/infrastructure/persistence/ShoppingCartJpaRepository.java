package com.example.ecommerce.cart.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ShoppingCartJpaRepository extends JpaRepository<ShoppingCartJpaEntity, UUID> {

    Optional<ShoppingCartJpaEntity> findFirstByCustomerIdAndStatusOrderByUpdatedAtDesc(UUID customerId,
                                                                                       String status);

    /**
     * Locks the active cart row so two concurrent checkouts cannot both read the same cart state.
     * The partial unique index {@code uq_carts_active_customer} is the second line of defence.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from ShoppingCartJpaEntity c
            where c.customerId = :customerId and c.status = :status
            """)
    Optional<ShoppingCartJpaEntity> findForUpdate(@Param("customerId") UUID customerId,
                                                  @Param("status") String status);
}
