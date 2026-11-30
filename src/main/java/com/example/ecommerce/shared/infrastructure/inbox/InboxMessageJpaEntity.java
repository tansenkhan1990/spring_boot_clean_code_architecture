package com.example.ecommerce.shared.infrastructure.inbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "inbox_messages")
@IdClass(InboxMessageJpaEntity.InboxKey.class)
@Getter
@Setter
@NoArgsConstructor
public class InboxMessageJpaEntity {

    @Id
    @Column(name = "consumer_name")
    private String consumerName;

    @Id
    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "processed_at", nullable = false)
    private Instant processedAt;

    public InboxMessageJpaEntity(String consumerName, UUID eventId, String eventType, Instant processedAt) {
        this.consumerName = consumerName;
        this.eventId = eventId;
        this.eventType = eventType;
        this.processedAt = processedAt;
    }

    public static final class InboxKey implements Serializable {

        private String consumerName;
        private UUID eventId;

        public InboxKey() {
        }

        public InboxKey(String consumerName, UUID eventId) {
            this.consumerName = consumerName;
            this.eventId = eventId;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof InboxKey key)) {
                return false;
            }
            return Objects.equals(consumerName, key.consumerName) && Objects.equals(eventId, key.eventId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(consumerName, eventId);
        }
    }
}
