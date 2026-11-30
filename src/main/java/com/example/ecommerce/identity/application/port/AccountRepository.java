package com.example.ecommerce.identity.application.port;

import com.example.ecommerce.identity.domain.Account;
import com.example.ecommerce.identity.domain.EmailAddress;
import com.example.ecommerce.shared.domain.id.AccountId;

import java.util.Optional;

public interface AccountRepository {

    Optional<Account> findById(AccountId id);

    Optional<Account> findByEmail(EmailAddress email);

    boolean existsByEmail(EmailAddress email);

    void save(Account account);
}
