package com.example.ecommerce.shared.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Base class collecting domain events raised by an aggregate. Events are pulled by the
 * persistence adapter inside the same transaction that persists the state change, which is what
 * makes the transactional outbox pattern possible.
 */
public abstract class AggregateRoot {

    private final List<DomainEvent> domainEvents = new ArrayList<>();

    protected void record(DomainEvent event) {
        domainEvents.add(event);
    }

    public List<DomainEvent> pendingEvents() {
        return List.copyOf(domainEvents);
    }

    /** Returns the collected events and clears the buffer; call once, after persistence. */
    public List<DomainEvent> pullEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }
}
