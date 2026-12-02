package com.example.ecommerce.shared.infrastructure.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboxJpaRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {

    /**
     * Claims a batch that is ready for dispatch without waiting for rows held by other workers.
     */
    @Query(value = """
            select * from outbox_events
            where status = 'PENDING' and next_attempt_at <= :now
            order by created_at asc, id asc
            for update skip locked
            limit :limit
            """, nativeQuery = true)
    List<OutboxEventJpaEntity> claimPending(@Param("now") Instant now,
                                            @Param("limit") int limit);

    long countByStatus(String status);

    @Query("select min(e.createdAt) from OutboxEventJpaEntity e where e.status = 'PENDING'")
    Optional<Instant> oldestPendingCreatedAt();
}
