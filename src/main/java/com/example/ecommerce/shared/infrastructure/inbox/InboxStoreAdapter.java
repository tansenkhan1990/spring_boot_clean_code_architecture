package com.example.ecommerce.shared.infrastructure.inbox;

import com.example.ecommerce.shared.application.port.InboxStore;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Durable consumer deduplication.
 *
 * <p>The insert uses {@code ON CONFLICT DO NOTHING} rather than catching a constraint violation:
 * in PostgreSQL a failed statement aborts the whole transaction, so catch-and-continue would leave
 * the business effect unable to commit. This method must join the caller's transaction
 * (MANDATORY) — that is what makes the dedupe record and the business effect atomic.</p>
 */
public final class InboxStoreAdapter implements InboxStore {

    private final EntityManager entityManager;

    public InboxStoreAdapter(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean recordIfNew(String consumerName, UUID eventId, String eventType, Instant now) {
        int inserted = entityManager.createNativeQuery("""
                        insert into inbox_messages (consumer_name, event_id, event_type, processed_at)
                        values (:consumer, :eventId, :eventType, :processedAt)
                        on conflict (consumer_name, event_id) do nothing
                        """)
                .setParameter("consumer", consumerName)
                .setParameter("eventId", eventId)
                .setParameter("eventType", eventType)
                .setParameter("processedAt", java.sql.Timestamp.from(now))
                .executeUpdate();
        return inserted > 0;
    }

    @Override
    @Transactional
    public int deleteProcessedBefore(Instant cutoff, int limit) {
        return entityManager.createNativeQuery("""
                        delete from inbox_messages
                        where (consumer_name, event_id) in (
                            select consumer_name, event_id from inbox_messages
                            where processed_at < :cutoff
                            order by processed_at asc
                            limit :limit
                        )
                        """)
                .setParameter("cutoff", java.sql.Timestamp.from(cutoff))
                .setParameter("limit", Math.max(1, limit))
                .executeUpdate();
    }
}
