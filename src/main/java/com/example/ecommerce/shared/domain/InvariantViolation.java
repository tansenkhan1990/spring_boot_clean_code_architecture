package com.example.ecommerce.shared.domain;

/**
 * A programming error: an invariant that should be impossible to break was broken. Never mapped
 * directly to a 4xx; it surfaces as a 500 with a correlation id so the bug can be found.
 */
public final class InvariantViolation extends RuntimeException implements DomainFailure {

    public InvariantViolation(String detail) {
        super("invariant.violated: " + detail);
    }

    @Override
    public ErrorCode code() {
        return ErrorCode.INVALID_ARGUMENT;
    }

    @Override
    public String detail() {
        return getMessage();
    }
}
