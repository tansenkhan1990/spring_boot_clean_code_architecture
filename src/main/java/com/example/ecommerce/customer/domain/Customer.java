package com.example.ecommerce.customer.domain;

import com.example.ecommerce.customer.domain.event.CustomerRegistered;
import com.example.ecommerce.shared.domain.AggregateRoot;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Instant;
import java.util.Objects;

/**
 * The customer profile. It references the account by identifier only and never stores
 * credentials, keeping identity and customer contexts independent.
 */
public final class Customer extends AggregateRoot {

    private final CustomerId id;
    private final AccountId accountId;
    private final String email;
    private String displayName;
    private String phone;
    private CustomerStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    private Customer(CustomerId id, AccountId accountId, String email, String displayName, String phone,
                     CustomerStatus status, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.accountId = accountId;
        this.email = email;
        this.displayName = displayName;
        this.phone = phone;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static Customer register(CustomerId id, AccountId accountId, String email, String displayName, Instant now) {
        Customer customer = new Customer(id, accountId, requireEmail(email), requireName(displayName), null,
                CustomerStatus.ACTIVE, now, now);
        customer.record(new CustomerRegistered(id.value(), accountId.value(), now));
        return customer;
    }

    public static Customer restore(CustomerId id, AccountId accountId, String email, String displayName,
                                   String phone, CustomerStatus status, Instant createdAt, Instant updatedAt) {
        return new Customer(id, accountId, email, displayName, phone, status, createdAt, updatedAt);
    }

    public void updateContact(String displayName, String phone, Instant now) {
        ensureActive();
        this.displayName = requireName(displayName);
        this.phone = normalisePhone(phone);
        this.updatedAt = now;
    }

    public void deactivate(Instant now) {
        this.status = CustomerStatus.DEACTIVATED;
        this.updatedAt = now;
    }

    public void ensureActive() {
        if (status != CustomerStatus.ACTIVE) {
            throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "customer is not active");
        }
    }

    private static String requireName(String value) {
        String name = Objects.requireNonNull(value, "displayName").trim();
        if (name.isEmpty() || name.length() > 100) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "displayName.invalid");
        }
        return name;
    }

    private static String requireEmail(String value) {
        String email = Objects.requireNonNull(value, "email").trim().toLowerCase(java.util.Locale.ROOT);
        if (email.isEmpty() || email.length() > 254) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "email.invalid");
        }
        return email;
    }

    private static String normalisePhone(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String phone = value.trim();
        if (phone.length() > 32) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "phone.invalid");
        }
        return phone;
    }

    public CustomerId id() {
        return id;
    }

    public AccountId accountId() {
        return accountId;
    }

    public String email() {
        return email;
    }

    public String displayName() {
        return displayName;
    }

    public String phone() {
        return phone;
    }

    public CustomerStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
