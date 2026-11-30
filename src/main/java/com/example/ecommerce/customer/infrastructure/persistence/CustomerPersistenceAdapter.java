package com.example.ecommerce.customer.infrastructure.persistence;

import com.example.ecommerce.customer.application.port.CustomerRepository;
import com.example.ecommerce.customer.domain.Customer;
import com.example.ecommerce.customer.domain.CustomerStatus;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.util.Optional;

public final class CustomerPersistenceAdapter implements CustomerRepository {

    private final CustomerJpaRepository repository;
    private final OutboxStore outbox;

    public CustomerPersistenceAdapter(CustomerJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public void save(Customer customer) {
        CustomerJpaEntity entity = repository.findById(customer.id().value()).orElseGet(CustomerJpaEntity::new);
        entity.setId(customer.id().value());
        entity.setAccountId(customer.accountId().value());
        entity.setEmail(customer.email());
        entity.setDisplayName(customer.displayName());
        entity.setPhone(customer.phone());
        entity.setStatus(customer.status().name());
        entity.setCreatedAt(customer.createdAt());
        entity.setUpdatedAt(customer.updatedAt());
        repository.save(entity);
        customer.pullEvents().forEach(outbox::append);
    }

    @Override
    public Optional<Customer> findById(CustomerId id) {
        return repository.findById(id.value()).map(this::toDomain);
    }

    @Override
    public Optional<Customer> findByAccountId(AccountId accountId) {
        return repository.findByAccountId(accountId.value()).map(this::toDomain);
    }

    @Override
    public boolean existsById(CustomerId id) {
        return repository.existsById(id.value());
    }

    private Customer toDomain(CustomerJpaEntity entity) {
        return Customer.restore(new CustomerId(entity.getId()), new AccountId(entity.getAccountId()),
                entity.getEmail(), entity.getDisplayName(), entity.getPhone(),
                CustomerStatus.valueOf(entity.getStatus()), entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
