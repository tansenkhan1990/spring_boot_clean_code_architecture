package com.example.ecommerce.inventory.api;

import com.example.ecommerce.shared.domain.id.ProductId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The inventory module's published contract. Mutating methods open (or join) a transaction: when
 * checkout calls {@code reserve} inside its own transaction, the reservation commits or rolls back
 * atomically with the order.
 */
public interface StockService {

    void reserve(UUID orderId, List<ReservationLine> lines, Instant now);

    void release(UUID orderId, Instant now);

    void commit(UUID orderId, Instant now);

    void addStock(ProductId productId, int quantity, Instant now);

    int available(ProductId productId);
}
