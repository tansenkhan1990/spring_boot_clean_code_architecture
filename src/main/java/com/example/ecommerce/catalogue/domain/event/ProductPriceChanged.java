package com.example.ecommerce.catalogue.domain.event;

import com.example.ecommerce.shared.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ProductPriceChanged(UUID productId, String amount, String currency,
                                  Instant occurredAt) implements DomainEvent {

    @Override
    public String eventType() {
        return "catalogue.product.price-changed.v1";
    }

    @Override
    public String aggregateType() {
        return "product";
    }

    @Override
    public UUID aggregateId() {
        return productId;
    }

    @Override
    public Map<String, Object> payload() {
        return Map.of("productId", productId.toString(),
                "unitPrice", Map.of("amount", amount, "currency", currency));
    }
}
