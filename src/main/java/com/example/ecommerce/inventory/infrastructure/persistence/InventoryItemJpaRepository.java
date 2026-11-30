package com.example.ecommerce.inventory.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryItemJpaRepository extends JpaRepository<InventoryItemJpaEntity, UUID> {

    Optional<InventoryItemJpaEntity> findByProductId(UUID productId);

    boolean existsByProductId(UUID productId);

    /**
     * Locks the requested rows in a single statement. Callers pass product ids in a deterministic
     * order so two concurrent reservations cannot deadlock against each other.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from InventoryItemJpaEntity i where i.productId in :productIds order by i.productId asc")
    List<InventoryItemJpaEntity> findByProductIdsForUpdate(@Param("productIds") Collection<UUID> productIds);
}
