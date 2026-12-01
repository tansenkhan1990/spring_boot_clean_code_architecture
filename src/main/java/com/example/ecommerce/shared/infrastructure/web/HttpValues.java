package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;

import java.util.UUID;

/** Parses request values into domain values, reporting malformed input as a business failure. */
public final class HttpValues {

    private HttpValues() {
    }

    public static UUID uuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, field + " must be a UUID");
        }
    }
}
