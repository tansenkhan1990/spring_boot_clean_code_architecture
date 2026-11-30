package com.example.ecommerce.bootstrap;

import com.example.ecommerce.checkout.application.ReconcilePayments;
import com.example.ecommerce.inventory.application.ReleaseExpiredReservations;
import com.example.ecommerce.shared.application.PurgeRetentionRecords;
import com.example.ecommerce.shared.infrastructure.messaging.OutboxDispatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Background workers.
 *
 * <p>Each job is guarded by its own try/catch: a failure in one must not stop the scheduler, and
 * the next tick retries anyway. The outbox dispatcher runs most frequently because it is the
 * latency-critical path between a committed transaction and a published event.</p>
 */
@Component
public class ScheduledWorkers {

    private static final Logger log = LoggerFactory.getLogger(ScheduledWorkers.class);

    private static final int RESERVATION_BATCH = 200;
    private static final int RECONCILIATION_BATCH = 50;

    private final OutboxDispatcher outboxDispatcher;
    private final ReleaseExpiredReservations releaseExpiredReservations;
    private final ReconcilePayments reconcilePayments;
    private final PurgeRetentionRecords purgeRetentionRecords;

    public ScheduledWorkers(OutboxDispatcher outboxDispatcher,
                            ReleaseExpiredReservations releaseExpiredReservations,
                            ReconcilePayments reconcilePayments,
                            PurgeRetentionRecords purgeRetentionRecords) {
        this.outboxDispatcher = outboxDispatcher;
        this.releaseExpiredReservations = releaseExpiredReservations;
        this.reconcilePayments = reconcilePayments;
        this.purgeRetentionRecords = purgeRetentionRecords;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:PT0.5S}")
    public void dispatchOutbox() {
        try {
            int published = outboxDispatcher.dispatchOnce();
            if (published > 0) {
                log.debug("outbox.dispatch published={}", published);
            }
        } catch (RuntimeException e) {
            log.error("outbox.dispatch.failed", e);
        }
    }

    @Scheduled(fixedDelayString = "${app.checkout.reservation-sweep-interval:PT1M}")
    public void releaseExpiredReservations() {
        try {
            int released = releaseExpiredReservations.execute(RESERVATION_BATCH);
            if (released > 0) {
                log.info("inventory.reservations.expired released={}", released);
            }
        } catch (RuntimeException e) {
            log.error("inventory.reservations.sweep.failed", e);
        }
    }

    @Scheduled(fixedDelayString = "${app.payment.reconciliation-interval:PT1M}")
    public void reconcilePayments() {
        try {
            int resolved = reconcilePayments.execute(RECONCILIATION_BATCH);
            if (resolved > 0) {
                log.info("payments.reconciled resolved={}", resolved);
            }
        } catch (RuntimeException e) {
            log.error("payments.reconciliation.failed", e);
        }
    }

    @Scheduled(fixedDelayString = "${app.checkout.idempotency-purge-interval:PT1H}")
    public void purgeRetentionRecords() {
        try {
            int deleted = purgeRetentionRecords.execute();
            if (deleted > 0) {
                log.info("retention.purged deleted={}", deleted);
            }
        } catch (RuntimeException e) {
            log.error("retention.purge.failed", e);
        }
    }
}
