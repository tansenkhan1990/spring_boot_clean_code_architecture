package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.ProductSearchCriteria;
import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.UnitOfWork;

public final class ListProducts {

    private final ProductRepository products;
    private final UnitOfWork unitOfWork;

    public ListProducts(ProductRepository products, UnitOfWork unitOfWork) {
        this.products = products;
        this.unitOfWork = unitOfWork;
    }

    public UseCaseResult<PageResult<Product>> execute(ProductSearchCriteria criteria) {
        return UseCaseResult.ok(unitOfWork.inReadOnlyTransaction(() -> products.search(criteria)));
    }
}
