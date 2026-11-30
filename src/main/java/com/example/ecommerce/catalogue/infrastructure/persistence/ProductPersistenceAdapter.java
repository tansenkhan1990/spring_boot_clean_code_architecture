package com.example.ecommerce.catalogue.infrastructure.persistence;

import com.example.ecommerce.catalogue.application.ProductSearchCriteria;
import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.catalogue.domain.ProductStatus;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Product persistence. The search uses the Criteria API so filters and sorting stay parameterised
 * (the sort field is mapped from an enum, never taken from the request as a string).
 */
public final class ProductPersistenceAdapter implements ProductRepository {

    private final ProductJpaRepository repository;
    private final EntityManager entityManager;
    private final OutboxStore outbox;

    public ProductPersistenceAdapter(ProductJpaRepository repository, EntityManager entityManager,
                                     OutboxStore outbox) {
        this.repository = repository;
        this.entityManager = entityManager;
        this.outbox = outbox;
    }

    @Override
    public void save(Product product) {
        ProductJpaEntity entity = repository.findById(product.id().value()).orElseGet(ProductJpaEntity::new);
        entity.setId(product.id().value());
        entity.setName(product.name());
        entity.setDescription(product.description());
        entity.setCategoryId(product.categoryId().value());
        entity.setUnitPrice(product.price().amount());
        entity.setCurrency(product.price().currency().name());
        entity.setStatus(product.status().name());
        entity.setCreatedAt(product.createdAt());
        entity.setUpdatedAt(product.updatedAt());
        repository.save(entity);
        product.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<Product> findById(ProductId id) {
        return repository.findById(id.value()).map(this::toDomain);
    }

    @Override
    public List<Product> findByIds(Collection<ProductId> ids) {
        List<java.util.UUID> values = ids.stream().map(ProductId::value).distinct().toList();
        if (values.isEmpty()) {
            return List.of();
        }
        return repository.findByIdIn(values).stream().map(this::toDomain).toList();
    }

    @Override
    public PageResult<Product> search(ProductSearchCriteria criteria) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        CriteriaQuery<ProductJpaEntity> query = cb.createQuery(ProductJpaEntity.class);
        Root<ProductJpaEntity> root = query.from(ProductJpaEntity.class);
        List<Predicate> predicates = predicates(cb, root, criteria);
        query.where(predicates.toArray(Predicate[]::new));
        query.orderBy(criteria.ascending()
                ? cb.asc(sortPath(cb, root, criteria))
                : cb.desc(sortPath(cb, root, criteria)));

        TypedQuery<ProductJpaEntity> typedQuery = entityManager.createQuery(query);
        typedQuery.setFirstResult(criteria.page() * criteria.size());
        typedQuery.setMaxResults(criteria.size());
        List<Product> content = typedQuery.getResultList().stream().map(this::toDomain).toList();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<ProductJpaEntity> countRoot = countQuery.from(ProductJpaEntity.class);
        countQuery.select(cb.count(countRoot));
        countQuery.where(predicates(cb, countRoot, criteria).toArray(Predicate[]::new));
        long total = entityManager.createQuery(countQuery).getSingleResult();

        return new PageResult<>(content, criteria.page(), criteria.size(), total);
    }

    @Override
    public boolean existsActiveInCategory(CategoryId categoryId) {
        return repository.existsByCategoryIdAndStatus(categoryId.value(), ProductStatus.ACTIVE.name());
    }

    private List<Predicate> predicates(CriteriaBuilder cb, Root<ProductJpaEntity> root,
                                       ProductSearchCriteria criteria) {
        List<Predicate> predicates = new ArrayList<>();
        if (criteria.status() != null) {
            predicates.add(cb.equal(root.get("status"), criteria.status().name()));
        }
        if (criteria.categoryId() != null) {
            predicates.add(cb.equal(root.get("categoryId"), criteria.categoryId().value()));
        }
        if (criteria.nameContains() != null && !criteria.nameContains().isBlank()) {
            String pattern = "%" + criteria.nameContains().trim().toLowerCase(Locale.ROOT) + "%";
            predicates.add(cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("description")), pattern)));
        }
        return predicates;
    }

    private jakarta.persistence.criteria.Path<?> sortPath(CriteriaBuilder cb, Root<ProductJpaEntity> root,
                                                          ProductSearchCriteria criteria) {
        return switch (criteria.sortBy()) {
            case NAME -> root.get("name");
            case PRICE -> root.get("unitPrice");
            case CREATED_AT -> root.get("createdAt");
        };
    }

    private Product toDomain(ProductJpaEntity entity) {
        return Product.restore(new ProductId(entity.getId()), entity.getName(), entity.getDescription(),
                new CategoryId(entity.getCategoryId()),
                Money.of(entity.getUnitPrice(), Currency.valueOf(entity.getCurrency())),
                ProductStatus.valueOf(entity.getStatus()), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
