package com.example.ecommerce.shared.application;

import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdempotencyStore;
import com.example.ecommerce.shared.application.port.InboxStore;

import java.time.Duration;
import java.time.Instant;

/**
 * Deletes dedupe and idempotency records past their retention window.
 *
 * <p>Both tables exist to make an operation exactly-once, and both only need to outlive the window
 * in which a duplicate can arrive: the client's retry window for idempotency keys, and the
 * provider's retry window for webhook deliveries. Without this job they grow without bound — every
 * checkout and every webhook leaves a row that is never read again.</p>
 *
 * <p>Each table is purged in a bounded batch so the delete never holds a long lock.</p>
 */
public final class PurgeRetentionRecords {

    private static final int BATCH_LIMIT = 1000;

    private final IdempotencyStore idempotency;
    private final InboxStore inbox;
    private final Clock clock;
    private final Duration idempotencyRetention;
    private final Duration inboxRetention;

    public PurgeRetentionRecords(IdempotencyStore idempotency, InboxStore inbox, Clock clock,
                                 Duration idempotencyRetention, Duration inboxRetention) {
        this.idempotency = idempotency;
        this.inbox = inbox;
        this.clock = clock;
        this.idempotencyRetention = idempotencyRetention;
        this.inboxRetention = inboxRetention;
    }

    /** Purges one bounded batch from each table and returns the total number of rows removed. */
    public int execute() {
        Instant now = clock.now();
        int idempotencyDeleted = idempotency.deleteCreatedBefore(now.minus(idempotencyRetention), BATCH_LIMIT);
        int inboxDeleted = inbox.deleteProcessedBefore(now.minus(inboxRetention), BATCH_LIMIT);
        return idempotencyDeleted + inboxDeleted;
    }
}
