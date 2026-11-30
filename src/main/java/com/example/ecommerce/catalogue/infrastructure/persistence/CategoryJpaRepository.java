package com.example.ecommerce.catalogue.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CategoryJpaRepository extends JpaRepository<CategoryJpaEntity, UUID> {

    boolean existsByNameIgnoreCase(String name);

    List<CategoryJpaEntity> findAllByOrderByNameAsc();
}
