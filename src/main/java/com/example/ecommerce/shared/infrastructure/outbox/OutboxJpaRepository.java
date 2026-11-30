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
     * publishing the same row concurrently; production PostgreSQL additionally uses
     * {@code FOR UPDATE SKIP LOCKED} (see the implementation notes in the README), which H2 cannot
     * express and which therefore is not used as a native query here.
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
