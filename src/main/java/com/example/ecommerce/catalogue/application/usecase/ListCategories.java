package com.example.ecommerce.catalogue.application.usecase;

import com.example.ecommerce.catalogue.application.port.CategoryRepository;
import com.example.ecommerce.catalogue.domain.Category;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CategoryId;

import java.util.List;

public final class ListCategories {

    private final CategoryRepository categories;
    private final UnitOfWork unitOfWork;

    public ListCategories(CategoryRepository categories, UnitOfWork unitOfWork) {
        this.categories = categories;
        this.unitOfWork = unitOfWork;
    }

    public UseCaseResult<List<Category>> execute() {
        return UseCaseResult.ok(unitOfWork.inReadOnlyTransaction(categories::findAll));
    }

    public UseCaseResult<Category> one(CategoryId categoryId) {
        return unitOfWork.inReadOnlyTransaction(() -> categories.findById(categoryId)
                .<UseCaseResult<Category>>map(UseCaseResult::ok)
                .orElseGet(() -> UseCaseResult.fail(ErrorCode.CATEGORY_NOT_FOUND, "category not found")));
    }
}
