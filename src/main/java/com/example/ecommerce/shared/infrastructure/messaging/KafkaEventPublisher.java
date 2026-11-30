package com.example.ecommerce.shared.infrastructure.messaging;

import com.example.ecommerce.shared.application.port.EventPublisher;
import com.example.ecommerce.shared.application.port.OutboxRecord;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Kafka publisher. The send is awaited so a broker rejection surfaces as a dispatch failure and
 * the outbox row is retried with backoff instead of being marked published.
 */
public final class KafkaEventPublisher implements EventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final long timeoutSeconds;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate, long timeoutSeconds) {
        this.kafkaTemplate = Objects.requireNonNull(kafkaTemplate, "kafkaTemplate");
        this.timeoutSeconds = timeoutSeconds;
    }

    @Override
    public void publish(OutboxRecord record) {
        try {
            kafkaTemplate.send(record.topic(), record.partitionKey(), record.payload())
                    .get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while publishing " + record.id(), e);
        } catch (Exception e) {
            throw new IllegalStateException("kafka publish failed for " + record.id() + ": " + e.getMessage(), e);
        }
    }
}
