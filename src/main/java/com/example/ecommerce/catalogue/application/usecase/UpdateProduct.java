package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.port.CategoryRepository;
import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

public final class UpdateProduct {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public UpdateProduct(ProductRepository products, CategoryRepository categories, UnitOfWork unitOfWork,
                         Clock clock) {
        this.products = products;
        this.categories = categories;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public UseCaseResult<Product> execute(ProductId productId, String name, String description,
                                          CategoryId categoryId, String priceAmount, String currencyCode,
                                          boolean published) {
        try {
            return unitOfWork.inTransaction(() -> {
                Product product = products.findById(productId)
                        .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_FOUND, "product not found"));
                if (!categories.existsById(categoryId)) {
                    throw new BusinessRuleViolation(ErrorCode.CATEGORY_NOT_FOUND, "category does not exist");
                }
                Money price = Money.of(priceAmount, Currency.parse(currencyCode));
                product.updateDetails(name, description, categoryId, price, published, clock.now());
                products.save(product);
                return UseCaseResult.ok(product);
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        } catch (IllegalArgumentException e) {
            return UseCaseResult.fail(ErrorCode.VALIDATION_FAILED, e.getMessage());
        }
    }
}
