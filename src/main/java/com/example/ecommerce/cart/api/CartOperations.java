package com.example.ecommerce.cart.api;

import com.example.ecommerce.shared.domain.id.CustomerId;

import java.util.UUID;

/** The cart module's published contract, used by checkout for the cart handoff. */
public interface CartOperations {

    CartSnapshot snapshot(CustomerId customerId);

    /** Locks the active cart and returns its lines; throws CART_EMPTY / CART_NOT_ACTIVE. */
    CartSnapshot requireCheckoutable(CustomerId customerId);

    void markCheckedOut(CustomerId customerId, UUID orderId);

    void reactivate(CustomerId customerId);
}
