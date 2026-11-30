package com.example.ecommerce.shared.domain;

/** Marker for expected, user-facing domain failures. */
public sealed interface DomainFailure permits BusinessRuleViolation, InvariantViolation {

    ErrorCode code();

    String detail();
}
