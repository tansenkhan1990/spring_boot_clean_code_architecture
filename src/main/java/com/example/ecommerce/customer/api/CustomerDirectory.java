package com.example.ecommerce.customer.api;

import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Instant;
import java.util.Optional;

/** The customer module's published contract; the only customer package other modules may import. */
public interface CustomerDirectory {

    CustomerId create(AccountId accountId, String email, String displayName, Instant now);

    CustomerProfile requireById(CustomerId customerId);

    CustomerProfile requireByAccountId(AccountId accountId);

    Optional<CustomerProfile> findByAccountId(AccountId accountId);

    void ensureActive(CustomerId customerId);
}
