package com.example.ecommerce.shared.infrastructure.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyJpaRepository extends JpaRepository<IdempotencyRecordJpaEntity, UUID> {

    @Query("""
            select r from IdempotencyRecordJpaEntity r
            where r.customerId = :customerId and r.operation = :operation and r.idempotencyKey = :key
            """)
    Optional<IdempotencyRecordJpaEntity> findByScope(@Param("customerId") UUID customerId,
                                                     @Param("operation") String operation,
                                                     @Param("key") String key);

    /**
     * Race-free claim: the unique constraint decides the winner, and ON CONFLICT keeps the losing
     * transaction usable so it can read the winner's row and answer 409 instead of 500.
     */
    @Modifying
    @Query(value = """
            insert into idempotency_records
                (id, customer_id, operation, idempotency_key, request_fingerprint, status,
                 claim_expires_at, attempt_count, version, created_at, updated_at)
            values (:id, :customerId, :operation, :key, :fingerprint, 'IN_PROGRESS',
                    :claimExpiresAt, 1, 0, :now, :now)
            on conflict (customer_id, operation, idempotency_key) do nothing
            """, nativeQuery = true)
    int tryInsert(@Param("id") UUID id, @Param("customerId") UUID customerId, @Param("operation") String operation,
                  @Param("key") String key, @Param("fingerprint") String fingerprint,
                  @Param("claimExpiresAt") Instant claimExpiresAt, @Param("now") Instant now);

    /**
     * Deletes a bounded batch of expired records. The limit keeps the delete short so it never holds
     * a long lock on a large table.
     */
    @Modifying
    @Query(value = """
            delete from idempotency_records
            where id in (
                select id from idempotency_records
                where created_at < :cutoff
                order by created_at asc
                limit :limit
            )
            """, nativeQuery = true)
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
