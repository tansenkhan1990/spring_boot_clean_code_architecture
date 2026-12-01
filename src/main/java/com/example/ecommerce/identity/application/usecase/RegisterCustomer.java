package com.example.ecommerce.identity.application.usecase;

import com.example.ecommerce.customer.api.CustomerDirectory;
import com.example.ecommerce.identity.application.dto.RegisteredAccount;
import com.example.ecommerce.identity.application.port.AccountRepository;
import com.example.ecommerce.identity.application.port.PasswordHasher;
import com.example.ecommerce.identity.domain.Account;
import com.example.ecommerce.identity.domain.EmailAddress;
import com.example.ecommerce.identity.domain.PasswordHash;
import com.example.ecommerce.shared.application.PersistenceConflictException;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Instant;

/**
 * Creates the credentials and the customer profile in one transaction: an account without a
 * customer profile would be unusable, and a customer profile without credentials unauthenticated.
 */
public final class RegisterCustomer {

    private final AccountRepository accounts;
    private final CustomerDirectory customers;
    private final PasswordHasher passwordHasher;
    private final UnitOfWork unitOfWork;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public RegisterCustomer(AccountRepository accounts, CustomerDirectory customers,
                            PasswordHasher passwordHasher, UnitOfWork unitOfWork,
                            IdGenerator idGenerator, Clock clock) {
        this.accounts = accounts;
        this.customers = customers;
        this.passwordHasher = passwordHasher;
        this.unitOfWork = unitOfWork;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public UseCaseResult<RegisteredAccount> execute(String email, String rawPassword, String displayName) {
        try {
            EmailAddress address = new EmailAddress(email);
            if (accounts.existsByEmail(address)) {
                return UseCaseResult.fail(ErrorCode.EMAIL_ALREADY_REGISTERED, "email already registered");
            }
            Instant now = clock.now();
            // Hash before opening the transaction: password hashing is deliberately slow and must
            // not hold a database connection while it runs.
            PasswordHash passwordHash = passwordHasher.hash(rawPassword);
            return unitOfWork.inTransaction(() -> {
                Account account = Account.register(new AccountId(idGenerator.nextId()), address,
                        passwordHash, now);
                accounts.save(account);
                CustomerId customerId = customers.create(account.id(), address.value(), displayName, now);
                return UseCaseResult.ok(new RegisteredAccount(account.id().value(), customerId.value(),
                        address.value()));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        } catch (PersistenceConflictException e) {
            return UseCaseResult.fail(ErrorCode.EMAIL_ALREADY_REGISTERED, "email already registered");
        }
    }
}
