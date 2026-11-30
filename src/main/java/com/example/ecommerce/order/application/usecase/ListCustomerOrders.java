package com.example.ecommerce.order.application.usecase;

import com.example.ecommerce.order.api.OrderView;
import com.example.ecommerce.order.application.port.OrderRepository;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.id.CustomerId;

public final class ListCustomerOrders {

    private final OrderRepository orders;
    private final UnitOfWork unitOfWork;

    public ListCustomerOrders(OrderRepository orders, UnitOfWork unitOfWork) {
        this.orders = orders;
        this.unitOfWork = unitOfWork;
    }

    public UseCaseResult<PageResult<OrderView>> execute(CustomerId customerId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            return UseCaseResult.fail(com.example.ecommerce.shared.domain.ErrorCode.VALIDATION_FAILED,
                    "invalid pagination");
        }
        PageResult<OrderView> result = unitOfWork.inReadOnlyTransaction(
                () -> orders.findPageByCustomer(customerId, page, size)
                        .map(GetOrder.OrderLifecycleViewMapper::toView));
        return UseCaseResult.ok(result);
    }
}
