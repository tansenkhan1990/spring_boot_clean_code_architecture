package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.ProductId;

public final class GetProduct {

    private final ProductRepository products;
    private final UnitOfWork unitOfWork;

    public GetProduct(ProductRepository products, UnitOfWork unitOfWork) {
        this.products = products;
        this.unitOfWork = unitOfWork;
    }

    public UseCaseResult<Product> execute(ProductId productId) {
        return unitOfWork.inReadOnlyTransaction(() -> products.findById(productId)
                .<UseCaseResult<Product>>map(UseCaseResult::ok)
                .orElseGet(() -> UseCaseResult.fail(ErrorCode.PRODUCT_NOT_FOUND, "product not found")));
    }
}
