package com.example.ecommerce.shared.infrastructure.outbox;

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

public interface OutboxJpaRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {

    /**
     * Claims a batch for dispatch. The pessimistic lock keeps two application instances from
     * publishing the same row concurrently.
     *
     * <p>Known limitation: this does not use {@code FOR UPDATE SKIP LOCKED}, so a second instance
     * blocks on the first instance's batch instead of claiming a different one. That is acceptable
     * for a single-instance deployment and is tracked in the gap register; adding
     * {@code SKIP LOCKED} requires a native query.</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select e from OutboxEventJpaEntity e
            where e.status = 'PENDING' and e.nextAttemptAt <= :now
            order by e.createdAt asc, e.id asc
            """)
    List<OutboxEventJpaEntity> claimPending(@Param("now") Instant now, Pageable pageable);

    long countByStatus(String status);

    @Query("select min(e.createdAt) from OutboxEventJpaEntity e where e.status = 'PENDING'")
    Optional<Instant> oldestPendingCreatedAt();
}
