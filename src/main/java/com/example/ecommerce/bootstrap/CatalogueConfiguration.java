package com.example.ecommerce.bootstrap;

import com.example.ecommerce.catalogue.application.CatalogueQueryService;
import com.example.ecommerce.catalogue.application.port.CategoryRepository;
import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.application.usecase.CreateCategory;
import com.example.ecommerce.catalogue.application.usecase.CreateProduct;
import com.example.ecommerce.catalogue.application.usecase.DeactivateProduct;
import com.example.ecommerce.catalogue.application.usecase.GetProduct;
import com.example.ecommerce.catalogue.application.usecase.ListCategories;
import com.example.ecommerce.catalogue.application.usecase.ListProducts;
import com.example.ecommerce.catalogue.application.usecase.UpdateProduct;
import com.example.ecommerce.catalogue.infrastructure.persistence.CategoryJpaRepository;
import com.example.ecommerce.catalogue.infrastructure.persistence.CategoryPersistenceAdapter;
import com.example.ecommerce.catalogue.infrastructure.persistence.ProductJpaRepository;
import com.example.ecommerce.catalogue.infrastructure.persistence.ProductPersistenceAdapter;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import jakarta.persistence.EntityManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the catalogue module: adapters first, then the use cases that depend on them. */
@Configuration(proxyBeanMethods = false)
public class CatalogueConfiguration {

    @Bean
    public ProductRepository productRepository(ProductJpaRepository repository, EntityManager entityManager,
                                               OutboxStore outboxStore) {
        return new ProductPersistenceAdapter(repository, entityManager, outboxStore);
    }

    @Bean
    public CategoryRepository categoryRepository(CategoryJpaRepository repository, OutboxStore outboxStore) {
        return new CategoryPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public CatalogueQueryService catalogueQueryService(ProductRepository productRepository) {
        return new CatalogueQueryService(productRepository);
    }

    @Bean
    public CreateCategory createCategory(CategoryRepository categoryRepository, UnitOfWork unitOfWork,
                                         IdGenerator idGenerator, Clock clock) {
        return new CreateCategory(categoryRepository, unitOfWork, idGenerator, clock);
    }

    @Bean
    public ListCategories listCategories(CategoryRepository categoryRepository, UnitOfWork unitOfWork) {
        return new ListCategories(categoryRepository, unitOfWork);
    }

    @Bean
    public CreateProduct createProduct(ProductRepository productRepository, CategoryRepository categoryRepository,
                                       UnitOfWork unitOfWork, IdGenerator idGenerator, Clock clock) {
        return new CreateProduct(productRepository, categoryRepository, unitOfWork, idGenerator, clock);
    }

    @Bean
    public UpdateProduct updateProduct(ProductRepository productRepository, CategoryRepository categoryRepository,
                                       UnitOfWork unitOfWork, Clock clock) {
        return new UpdateProduct(productRepository, categoryRepository, unitOfWork, clock);
    }

    @Bean
    public DeactivateProduct deactivateProduct(ProductRepository productRepository, UnitOfWork unitOfWork,
                                               Clock clock) {
        return new DeactivateProduct(productRepository, unitOfWork, clock);
    }

    @Bean
    public GetProduct getProduct(ProductRepository productRepository, UnitOfWork unitOfWork) {
        return new GetProduct(productRepository, unitOfWork);
    }

    @Bean
    public ListProducts listProducts(ProductRepository productRepository, UnitOfWork unitOfWork) {
        return new ListProducts(productRepository, unitOfWork);
    }
}
