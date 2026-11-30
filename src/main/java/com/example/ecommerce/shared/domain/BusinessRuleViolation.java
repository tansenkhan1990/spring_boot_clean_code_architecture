package com.example.ecommerce.shared.domain;

/**
 * An expected business rule violation. It is a normal outcome, mapped to a 4xx response by the
 * HTTP adapter and never logged as an error.
 */
public final class BusinessRuleViolation extends RuntimeException implements DomainFailure {

    private final ErrorCode code;

    public BusinessRuleViolation(ErrorCode code, String detail) {
        super(code + ": " + detail);
        this.code = code;
    }

    @Override
    public ErrorCode code() {
        return code;
    }

    @Override
    public String detail() {
        return getMessage();
    }
}
