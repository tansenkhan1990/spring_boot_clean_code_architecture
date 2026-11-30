package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.ProductId;

public final class DeactivateProduct {

    private final ProductRepository products;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public DeactivateProduct(ProductRepository products, UnitOfWork unitOfWork, Clock clock) {
        this.products = products;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public UseCaseResult<Void> execute(ProductId productId) {
        try {
            return unitOfWork.inTransaction(() -> {
                Product product = products.findById(productId)
                        .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_FOUND, "product not found"));
                product.deactivate(clock.now());
                products.save(product);
                return UseCaseResult.<Void>ok(null);
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }
}
