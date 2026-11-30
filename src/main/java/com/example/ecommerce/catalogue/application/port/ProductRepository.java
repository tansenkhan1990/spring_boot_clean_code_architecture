package com.example.ecommerce.catalogue.application.port;

import com.example.ecommerce.catalogue.application.ProductSearchCriteria;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository {

    void save(Product product);

    Optional<Product> findById(ProductId id);

    List<Product> findByIds(Collection<ProductId> ids);

    PageResult<Product> search(ProductSearchCriteria criteria);

    boolean existsActiveInCategory(CategoryId categoryId);
}
