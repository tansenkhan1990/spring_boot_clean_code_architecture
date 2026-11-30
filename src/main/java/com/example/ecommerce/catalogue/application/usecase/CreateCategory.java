package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.port.CategoryRepository;
import com.example.ecommerce.catalogue.domain.Category;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CategoryId;

public final class CreateCategory {

    private final CategoryRepository categories;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public CreateCategory(CategoryRepository categories, UnitOfWork unitOfWork, IdGenerator idGenerator,
                          Clock clock) {
        this.categories = categories;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public UseCaseResult<Category> execute(String name, CategoryId parentId) {
        try {
            return unitOfWork.inTransaction(() -> {
                if (parentId != null && !categories.existsById(parentId)) {
                    throw new BusinessRuleViolation(ErrorCode.CATEGORY_NOT_FOUND,
                            "parent category does not exist");
                }
                if (categories.existsByName(name == null ? "" : name.trim())) {
                    throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED,
                            "category name already exists");
                }
                CategoryId id = new CategoryId(idGenerator.nextId());
                Category category = Category.create(id, name, parentId, clock.now());
                categories.save(category);
                return UseCaseResult.ok(category);
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }
}
