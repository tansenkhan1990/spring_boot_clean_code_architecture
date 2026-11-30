package com.example.ecommerce.customer.api;

import com.example.ecommerce.shared.domain.id.CustomerId;

/** Published, immutable view of a customer. Other modules never see the aggregate. */
public record CustomerProfile(
        CustomerId customerId,
        String email,
        String displayName,
        String phone,
        String status) {
}
