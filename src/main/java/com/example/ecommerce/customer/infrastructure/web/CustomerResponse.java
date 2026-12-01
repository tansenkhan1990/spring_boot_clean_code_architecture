package com.example.ecommerce.customer.infrastructure.web;

import com.example.ecommerce.customer.api.CustomerProfile;

import java.util.UUID;

public record CustomerResponse(UUID customerId, String email, String displayName, String phone, String status) {

    public static CustomerResponse from(CustomerProfile profile) {
        return new CustomerResponse(profile.customerId().value(), profile.email(), profile.displayName(),
                profile.phone(), profile.status());
    }
}
