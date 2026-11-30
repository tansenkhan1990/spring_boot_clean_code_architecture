package com.example.ecommerce.inventory.application.port;

import com.example.ecommerce.inventory.domain.InventoryItem;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository {

    void save(InventoryItem item);

    Optional<InventoryItem> findByProductId(ProductId productId);

    /**
     * Loads the rows with a pessimistic write lock, ordered by a stable key so that concurrent
     * checkout transactions acquire locks in the same order and cannot deadlock each other.
     */
    List<InventoryItem> findByProductIdsForUpdate(Collection<ProductId> productIds);

    boolean existsByProductId(ProductId productId);
}
