package com.example.ecommerce.catalogue.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ProductJpaRepository extends JpaRepository<ProductJpaEntity, UUID> {

    List<ProductJpaEntity> findByIdIn(Collection<UUID> ids);

    boolean existsByCategoryIdAndStatus(UUID categoryId, String status);
}
