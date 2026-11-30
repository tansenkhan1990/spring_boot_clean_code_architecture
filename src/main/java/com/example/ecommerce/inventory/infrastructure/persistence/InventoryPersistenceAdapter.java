package com.example.ecommerce.inventory.infrastructure.persistence;

import com.example.ecommerce.inventory.application.port.InventoryRepository;
import com.example.ecommerce.inventory.domain.InventoryItem;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.id.InventoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public final class InventoryPersistenceAdapter implements InventoryRepository {

    private final InventoryItemJpaRepository repository;
    private final OutboxStore outbox;

    public InventoryPersistenceAdapter(InventoryItemJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(InventoryItem item) {
        InventoryItemJpaEntity entity = repository.findById(item.id().value())
                .orElseGet(InventoryItemJpaEntity::new);
        entity.setId(item.id().value());
        entity.setProductId(item.productId().value());
        entity.setOnHandQuantity(item.onHandQuantity());
        entity.setReservedQuantity(item.reservedQuantity());
        entity.setCreatedAt(item.createdAt());
        entity.setUpdatedAt(item.updatedAt());
        repository.save(entity);
        item.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<InventoryItem> findByProductId(ProductId productId) {
        return repository.findByProductId(productId.value()).map(this::toDomain);
    }

    @Override
    public List<InventoryItem> findByProductIdsForUpdate(Collection<ProductId> productIds) {
        List<java.util.UUID> values = productIds.stream().map(id -> id.value()).distinct().toList();
        if (values.isEmpty()) {
            return List.of();
        }
        return repository.findByProductIdsForUpdate(values).stream().map(this::toDomain).toList();
    }

    @Override
    public boolean existsByProductId(ProductId productId) {
        return repository.existsByProductId(productId.value());
    }

    private InventoryItem toDomain(InventoryItemJpaEntity entity) {
        return InventoryItem.restore(new InventoryId(entity.getId()), new ProductId(entity.getProductId()),
                entity.getOnHandQuantity(), entity.getReservedQuantity(), entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
