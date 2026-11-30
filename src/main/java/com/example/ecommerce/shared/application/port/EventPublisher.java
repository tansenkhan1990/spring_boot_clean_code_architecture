package com.example.ecommerce.shared.application.port;

/** Serialises an outbox record to the broker. Failures leave the outbox row pending. */
public interface EventPublisher {

    void publish(OutboxRecord record);
}
