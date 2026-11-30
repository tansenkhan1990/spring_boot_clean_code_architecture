package com.example.ecommerce.identity.infrastructure.persistence;

import com.example.ecommerce.identity.application.port.AccountRepository;
import com.example.ecommerce.identity.domain.Account;
import com.example.ecommerce.identity.domain.AccountStatus;
import com.example.ecommerce.identity.domain.EmailAddress;
import com.example.ecommerce.identity.domain.PasswordHash;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.domain.id.AccountId;

import java.util.LinkedHashSet;
import java.util.Optional;

public final class AccountPersistenceAdapter implements AccountRepository {

    private final AccountJpaRepository repository;
    private final OutboxStore outbox;

    public AccountPersistenceAdapter(AccountJpaRepository repository, OutboxStore outbox) {
        this.repository = repository;
        this.outbox = outbox;
    }

    @Override
    public Optional<Account> findById(AccountId id) {
        return repository.findById(id.value()).map(this::toDomain);
    }

    @Override
    public Optional<Account> findByEmail(EmailAddress email) {
        return repository.findByEmail(email.value()).map(this::toDomain);
    }

    @Override
    public boolean existsByEmail(EmailAddress email) {
        return repository.existsByEmail(email.value());
    }

    @Override
    public void save(Account account) {
        AccountJpaEntity entity = repository.findById(account.id().value()).orElseGet(AccountJpaEntity::new);
        entity.setId(account.id().value());
        entity.setEmail(account.email().value());
        entity.setPasswordHash(account.passwordHash().value());
        entity.setStatus(account.status().name());
        entity.setFailedLoginCount(account.failedLoginCount());
        entity.setLockedUntil(account.lockedUntil());
        entity.setCreatedAt(account.createdAt());
        entity.setUpdatedAt(account.updatedAt());
        entity.setRoles(new LinkedHashSet<>(account.roles()));
        repository.save(entity);
        account.pullEvents().forEach(outbox::append);
    }

    private Account toDomain(AccountJpaEntity entity) {
        return Account.restore(new AccountId(entity.getId()), new EmailAddress(entity.getEmail()),
                new PasswordHash(entity.getPasswordHash()), new LinkedHashSet<>(entity.getRoles()),
                AccountStatus.valueOf(entity.getStatus()), entity.getFailedLoginCount(), entity.getLockedUntil(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
