package com.example.ecommerce.catalogue.infrastructure.persistence;

import com.example.ecommerce.catalogue.application.port.CategoryRepository;
import com.example.ecommerce.catalogue.domain.Category;
import com.example.ecommerce.catalogue.domain.CategoryStatus;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.id.CategoryId;

import java.util.List;
import java.util.Optional;

public final class CategoryPersistenceAdapter implements CategoryRepository {

    private final CategoryJpaRepository repository;
    private final OutboxStore outbox;

    public CategoryPersistenceAdapter(CategoryJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(Category category) {
        CategoryJpaEntity entity = repository.findById(category.id().value()).orElseGet(CategoryJpaEntity::new);
        entity.setId(category.id().value());
        entity.setName(category.name());
        entity.setParentId(category.parentId() == null ? null : category.parentId().value());
        entity.setStatus(category.status().name());
        entity.setCreatedAt(category.createdAt());
        entity.setUpdatedAt(category.updatedAt());
        repository.save(entity);
        category.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<Category> findById(CategoryId id) {
        return repository.findById(id.value()).map(this::toDomain);
    }

    @Override
    public List<Category> findAll() {
        return repository.findAllByOrderByNameAsc().stream().map(this::toDomain).toList();
    }

    @Override
    public boolean existsById(CategoryId id) {
        return repository.existsById(id.value());
    }

    @Override
    public boolean existsByName(String name) {
        return repository.existsByNameIgnoreCase(name);
    }

    private Category toDomain(CategoryJpaEntity entity) {
        return Category.restore(new CategoryId(entity.getId()), entity.getName(),
                entity.getParentId() == null ? null : new CategoryId(entity.getParentId()),
                CategoryStatus.valueOf(entity.getStatus()), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
