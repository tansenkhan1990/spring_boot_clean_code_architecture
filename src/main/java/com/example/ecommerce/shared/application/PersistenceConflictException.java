package com.example.ecommerce.shared.application;

/**
 * Raised by persistence adapters when a database constraint rejects a write (for example a
 * unique email under a concurrent registration). It keeps SQL/JPA exceptions out of application
 * code while preserving the fact that the conflict is an expected race, not a bug.
 */
public class PersistenceConflictException extends RuntimeException {

    private final String constraint;

    public PersistenceConflictException(String constraint, Throwable cause) {
        super("persistence conflict: " + constraint, cause);
        this.constraint = constraint;
    }

    public String constraint() {
        return constraint;
    }
}
