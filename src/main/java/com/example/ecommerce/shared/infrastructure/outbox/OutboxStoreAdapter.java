package com.example.ecommerce.shared.infrastructure.outbox;

import com.example.ecommerce.shared.application.JsonText;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.OutboxRecord;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.DomainEvent;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Writes domain events into the transactional outbox. {@link #append} is annotated MANDATORY: an
 * event written outside a transaction could be published for a state change that later rolls back,
 * which is exactly the dual-write problem the outbox exists to prevent.
 */
public final class OutboxStoreAdapter implements OutboxStore {

    private static final String PENDING = "PENDING";
    private static final String PUBLISHED = "PUBLISHED";
    private static final String DEAD = "DEAD";
    private static final Duration BASE_BACKOFF = Duration.ofSeconds(1);
    private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

    private final OutboxJpaRepository repository;
    private final IdGenerator idGenerator;
    private final String topicPrefix;
    private final String producer;

    public OutboxStoreAdapter(OutboxJpaRepository repository, IdGenerator idGenerator, String topicPrefix,
                              String producer) {
        this.repository = repository;
        this.idGenerator = idGenerator;
        this.topicPrefix = topicPrefix;
        this.producer = producer;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(DomainEvent event) {
        OutboxEventJpaEntity entity = new OutboxEventJpaEntity();
        entity.setId(idGenerator.nextId());
        entity.setAggregateType(event.aggregateType());
        entity.setAggregateId(event.aggregateId());
        entity.setEventType(event.eventType());
        entity.setEventVersion(parseVersion(event.eventType()));
        entity.setTopic(topicFor(event.aggregateType()));
        entity.setPartitionKey(event.aggregateId().toString());
        entity.setPayload(JsonText.write(envelope(entity.getId(), event)));
        entity.setHeaders(JsonText.write(headers()));
        entity.setStatus(PENDING);
        entity.setAttemptCount(0);
        entity.setCreatedAt(event.occurredAt());
        entity.setNextAttemptAt(event.occurredAt());
        repository.save(entity);
    }

    @Override
    @Transactional
    public List<OutboxRecord> claimPending(int limit, Instant now) {
        return repository.claimPending(now, PageRequest.of(0, Math.max(1, limit))).stream()
                .map(entity -> new OutboxRecord(entity.getId(), entity.getAggregateType(), entity.getAggregateId(),
                        entity.getEventType(), entity.getEventVersion(), entity.getTopic(),
                        entity.getPartitionKey(), entity.getPayload(), entity.getHeaders(),
                        entity.getAttemptCount()))
                .toList();
    }

    @Override
    @Transactional
    public void markPublished(List<UUID> ids, Instant now) {
        if (ids.isEmpty()) {
            return;
        }
        repository.findAllById(ids).forEach(entity -> {
            entity.setStatus(PUBLISHED);
            entity.setPublishedAt(now);
            entity.setLastError(null);
            repository.save(entity);
        });
    }

    @Override
    @Transactional
    public void markFailed(UUID id, Instant nextAttemptAt, String error, int maxAttempts) {
        repository.findById(id).ifPresent(entity -> {
            int attempts = entity.getAttemptCount() + 1;
            entity.setAttemptCount(attempts);
            entity.setLastError(error == null ? "publish failed" : error.substring(0, Math.min(500, error.length())));
            entity.setNextAttemptAt(nextAttemptAt);
            if (attempts >= maxAttempts) {
                entity.setStatus(DEAD);
            }
            repository.save(entity);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public long pendingCount() {
        return repository.countByStatus(PENDING);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Instant> oldestPendingCreatedAt() {
        return repository.oldestPendingCreatedAt();
    }

    /** Exponential backoff with a cap; the caller supplies the attempt count. */
    public static Duration backoff(int attempt) {
        long seconds = Math.min(MAX_BACKOFF.toSeconds(), (long) Math.pow(2, Math.min(attempt, 10)));
        return BASE_BACKOFF.multipliedBy(Math.max(1, seconds));
    }

    /** Backoff for the next attempt, given how many attempts have already failed. */
    public static Duration backoffForAttempt(int attemptsAlreadyFailed) {
        return backoff(Math.max(1, attemptsAlreadyFailed));
    }

    private Map<String, Object> envelope(UUID eventId, DomainEvent event) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId.toString());
        envelope.put("eventType", event.eventType());
        envelope.put("eventVersion", parseVersion(event.eventType()));
        envelope.put("aggregateType", event.aggregateType());
        envelope.put("aggregateId", event.aggregateId().toString());
        envelope.put("occurredAt", event.occurredAt().toString());
        envelope.put("producer", producer);
        envelope.put("correlationId", MDC.get("correlationId"));
        envelope.put("causationId", MDC.get("causationId"));
        envelope.put("payload", event.payload());
        return envelope;
    }

    private Map<String, Object> headers() {
        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("correlationId", MDC.get("correlationId"));
        headers.put("traceId", MDC.get("traceId"));
        headers.put("producer", producer);
        return headers;
    }

    private String topicFor(String aggregateType) {
        return topicPrefix + "." + aggregateType + ".events.v1";
    }

    private int parseVersion(String eventType) {
        int marker = eventType.lastIndexOf(".v");
        if (marker < 0) {
            return 1;
        }
        try {
            return Integer.parseInt(eventType.substring(marker + 2));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
