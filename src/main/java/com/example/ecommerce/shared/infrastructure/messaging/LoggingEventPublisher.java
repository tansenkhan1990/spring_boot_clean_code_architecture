package com.example.ecommerce.shared.infrastructure.messaging;

import com.example.ecommerce.shared.application.port.EventPublisher;
import com.example.ecommerce.shared.application.port.OutboxRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default publisher: writes the envelope to the log. It keeps the outbox dispatcher exercised in
 * environments without a broker, and it is the honest fallback when {@code app.messaging.type} is
 * not configured — silently dropping events would be worse than logging them.
 */
public final class LoggingEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisher.class);

    @Override
    public void publish(OutboxRecord record) {
        log.info("outbox.publish topic={} key={} type={} id={} payload={}", record.topic(),
                record.partitionKey(), record.eventType(), record.id(), record.payload());
    }
}
