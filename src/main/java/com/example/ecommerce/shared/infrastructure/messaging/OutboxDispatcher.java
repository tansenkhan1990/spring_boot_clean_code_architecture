package com.example.ecommerce.shared.infrastructure.messaging;

import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.EventPublisher;
import com.example.ecommerce.shared.application.port.OutboxRecord;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.infrastructure.outbox.OutboxStoreAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Drains the transactional outbox.
 *
 * <p>Each batch is claimed in its own transaction, published outside any transaction, then marked
 * in a third transaction. Publishing inside the claim transaction would hold row locks for the
 * duration of a network call; marking before publishing would lose events on a crash.</p>
 */
public final class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);

    private final OutboxStore outbox;
    private final EventPublisher publisher;
    private final Clock clock;
    private final int batchSize;
    private final int maxAttempts;

    public OutboxDispatcher(OutboxStore outbox, EventPublisher publisher, Clock clock, int batchSize,
                            int maxAttempts) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.clock = clock;
        this.batchSize = Math.max(1, batchSize);
        this.maxAttempts = Math.max(1, maxAttempts);
    }

    /** Publishes one batch and returns the number of events that reached the broker. */
    public int dispatchOnce() {
        Instant now = clock.now();
        List<OutboxRecord> batch = outbox.claimPending(batchSize, now);
        if (batch.isEmpty()) {
            return 0;
        }
        List<UUID> published = new ArrayList<>();
        for (OutboxRecord record : batch) {
            try {
                publisher.publish(record);
                published.add(record.id());
            } catch (RuntimeException e) {
                log.warn("outbox.dispatch.failed id={} type={} error={}", record.id(), record.eventType(),
                        e.getMessage());
                // Back off by the number of attempts already made, not by a constant: otherwise a
                // permanently failing event is retried at full speed until it goes DEAD.
                outbox.markFailed(record.id(), now.plus(OutboxStoreAdapter.backoffForAttempt(record.attemptCount())),
                        e.getMessage(), maxAttempts);
            }
        }
        outbox.markPublished(published, clock.now());
        return published.size();
    }
}
