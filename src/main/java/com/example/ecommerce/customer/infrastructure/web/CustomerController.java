package com.example.ecommerce.customer.infrastructure.web;

import com.example.ecommerce.customer.api.CustomerDirectory;
import com.example.ecommerce.customer.infrastructure.web.CustomerResponse;
import com.example.ecommerce.shared.infrastructure.web.AuthenticatedCustomer;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own profile. The subject comes from the token, never from the request. */
@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerDirectory customers;

    public CustomerController(CustomerDirectory customers) {
        this.customers = customers;
    }

    @GetMapping("/me")
    public CustomerResponse me(Authentication authentication) {
        return CustomerResponse.from(customers.requireById(AuthenticatedCustomer.customerId(authentication)));
    }
}
