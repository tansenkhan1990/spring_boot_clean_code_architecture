package com.example.ecommerce.customer.application.port;

import com.example.ecommerce.customer.domain.Customer;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.util.Optional;

public interface CustomerRepository {

    void save(Customer customer);

    Optional<Customer> findById(CustomerId id);

    Optional<Customer> findByAccountId(AccountId accountId);

    boolean existsById(CustomerId id);
}
