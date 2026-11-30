package com.example.ecommerce.identity.domain;

import com.example.ecommerce.identity.domain.event.AccountRegistered;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.AccountId;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Credentials and account status. Hashing is a port concern; this aggregate only stores the
 * encoded value and decides whether authentication may proceed.
 */
public final class Account extends AggregateRoot {

    private final AccountId id;
    private final EmailAddress email;
    private PasswordHash passwordHash;
    private final Set<Role> roles;
    private AccountStatus status;
    private int failedLoginCount;
    private Instant lockedUntil;
    private final Instant createdAt;
    private Instant updatedAt;

    private Account(AccountId id, EmailAddress email, PasswordHash passwordHash, Set<Role> roles,
                    AccountStatus status, int failedLoginCount, Instant lockedUntil,
                    Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.roles = new LinkedHashSet<>(roles);
        this.status = status;
        this.failedLoginCount = failedLoginCount;
        this.lockedUntil = lockedUntil;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static Account register(AccountId id, EmailAddress email, PasswordHash passwordHash, Instant now) {
        Account account = new Account(id, email, passwordHash, Set.of(Role.CUSTOMER),
                AccountStatus.ACTIVE, 0, null, now, now);
        account.record(new AccountRegistered(id.value(), email.value(), now));
        return account;
    }

    /** Rehydration for the persistence adapter; performs no validation beyond non-null state. */
    public static Account restore(AccountId id, EmailAddress email, PasswordHash passwordHash,
                                  Set<Role> roles, AccountStatus status, int failedLoginCount,
                                  Instant lockedUntil, Instant createdAt, Instant updatedAt) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(roles, "roles");
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("account.roles.empty");
        }
        return new Account(id, email, passwordHash, roles, status, failedLoginCount, lockedUntil,
                createdAt, updatedAt);
    }

    public void ensureCanAuthenticate(Instant now) {
        if (status == AccountStatus.DISABLED) {
            throw new BusinessRuleViolation(ErrorCode.ACCOUNT_DISABLED, "account disabled");
        }
        if (status == AccountStatus.LOCKED) {
            if (lockedUntil != null && now.isBefore(lockedUntil)) {
                throw new BusinessRuleViolation(ErrorCode.ACCOUNT_LOCKED, "account locked");
            }
            status = AccountStatus.ACTIVE;
            lockedUntil = null;
            failedLoginCount = 0;
            updatedAt = now;
        }
    }

    public void recordFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        failedLoginCount++;
        if (failedLoginCount >= maxAttempts) {
            status = AccountStatus.LOCKED;
            lockedUntil = now.plus(lockDuration);
        }
        updatedAt = now;
    }

    public void recordSuccessfulLogin(Instant now) {
        failedLoginCount = 0;
        lockedUntil = null;
        if (status == AccountStatus.LOCKED) {
            status = AccountStatus.ACTIVE;
        }
        updatedAt = now;
    }

    public void changePassword(PasswordHash newHash, Instant now) {
        this.passwordHash = Objects.requireNonNull(newHash, "newHash");
        this.updatedAt = now;
    }

    public void grantRole(Role role, Instant now) {
        if (roles.add(Objects.requireNonNull(role, "role"))) {
            this.updatedAt = now;
        }
    }

    public void disable(Instant now) {
        this.status = AccountStatus.DISABLED;
        this.updatedAt = now;
    }

    public AccountId id() {
        return id;
    }

    public EmailAddress email() {
        return email;
    }

    public PasswordHash passwordHash() {
        return passwordHash;
    }

    public Set<Role> roles() {
        return Collections.unmodifiableSet(roles);
    }

    public AccountStatus status() {
        return status;
    }

    public int failedLoginCount() {
        return failedLoginCount;
    }

    public Instant lockedUntil() {
        return lockedUntil;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
