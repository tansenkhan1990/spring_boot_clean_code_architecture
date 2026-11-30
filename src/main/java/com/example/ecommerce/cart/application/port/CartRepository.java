package com.example.ecommerce.cart.application.port;

import com.example.ecommerce.cart.domain.ShoppingCart;
import com.example.ecommerce.shared.domain.id.CartId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.util.Optional;

public interface CartRepository {

    void save(ShoppingCart cart);

    Optional<ShoppingCart> findById(CartId cartId);

    Optional<ShoppingCart> findActiveByCustomerId(CustomerId customerId);

    Optional<ShoppingCart> findActiveByCustomerIdForUpdate(CustomerId customerId);

    Optional<ShoppingCart> findCheckedOutByCustomerId(CustomerId customerId);
}
