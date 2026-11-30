package com.example.ecommerce.catalogue.application.port;

import com.example.ecommerce.catalogue.domain.Category;
import com.example.ecommerce.shared.domain.id.CategoryId;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository {

    void save(Category category);

    Optional<Category> findById(CategoryId id);

    List<Category> findAll();

    boolean existsById(CategoryId id);

    boolean existsByName(String name);
}
