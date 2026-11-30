package com.example.ecommerce.customer.application;

import com.example.ecommerce.customer.api.CustomerDirectory;
import com.example.ecommerce.customer.api.CustomerProfile;
import com.example.ecommerce.customer.application.port.CustomerRepository;
import com.example.ecommerce.customer.domain.Customer;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.application.port.IdGenerator;

import java.time.Instant;
import java.util.Optional;

/** Adapter from the customer module's internals to its published contract. */
public final class CustomerDirectoryService implements CustomerDirectory {

    private final CustomerRepository customers;
    private final IdGenerator idGenerator;

    public CustomerDirectoryService(CustomerRepository customers, IdGenerator idGenerator) {
        this.customers = customers;
        this.idGenerator = idGenerator;
    }

    @Override
    public CustomerId create(AccountId accountId, String email, String displayName, Instant now) {
        Customer customer = Customer.register(new CustomerId(idGenerator.nextId()), accountId, email,
                displayName, now);
        customers.save(customer);
        return customer.id();
    }

    @Override
    public CustomerProfile requireById(CustomerId customerId) {
        return customers.findById(customerId)
                .map(this::toProfile)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CUSTOMER_NOT_FOUND, "customer not found"));
    }

    @Override
    public CustomerProfile requireByAccountId(AccountId accountId) {
        return customers.findByAccountId(accountId)
                .map(this::toProfile)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CUSTOMER_NOT_FOUND, "customer profile not found"));
    }

    @Override
    public Optional<CustomerProfile> findByAccountId(AccountId accountId) {
        return customers.findByAccountId(accountId).map(this::toProfile);
    }

    @Override
    public void ensureActive(CustomerId customerId) {
        Customer customer = customers.findById(customerId)
                .orElseThrow(() -> new BusinessRuleViolation(ErrorCode.CUSTOMER_NOT_FOUND, "customer not found"));
        customer.ensureActive();
    }

    private CustomerProfile toProfile(Customer customer) {
        return new CustomerProfile(customer.id(), customer.email(), customer.displayName(),
                customer.phone(), customer.status().name());
    }
}
