package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.port.CategoryRepository;
import com.example.ecommerce.catalogue.application.port.ProductRepository;
import com.example.ecommerce.catalogue.domain.Product;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CategoryId;
import com.example.ecommerce.shared.domain.id.ProductId;

public final class CreateProduct {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public CreateProduct(ProductRepository products, CategoryRepository categories, UnitOfWork unitOfWork,
                         IdGenerator idGenerator, Clock clock) {
        this.products = products;
        this.categories = categories;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public UseCaseResult<Product> execute(String name, String description, CategoryId categoryId,
                                          String priceAmount, String currencyCode, boolean published) {
        try {
            if (!categories.existsById(categoryId)) {
                return UseCaseResult.fail(ErrorCode.CATEGORY_NOT_FOUND, "category does not exist");
            }
            Money price = Money.of(priceAmount, Currency.parse(currencyCode));
            ProductId productId = new ProductId(idGenerator.nextId());
            return unitOfWork.inTransaction(() -> {
                Product product = Product.create(productId, name, description, categoryId, price, published,
                        clock.now());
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
