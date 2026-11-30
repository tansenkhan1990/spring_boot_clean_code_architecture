package com.example.ecommerce.order.application.port;

import com.example.ecommerce.order.domain.Order;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.OrderId;

import java.util.Optional;

public interface OrderRepository {

    void save(Order order);

    Optional<Order> findById(OrderId orderId);

    Optional<Order> findByIdForUpdate(OrderId orderId);

    PageResult<Order> findPageByCustomer(CustomerId customerId, int page, int size);
}
