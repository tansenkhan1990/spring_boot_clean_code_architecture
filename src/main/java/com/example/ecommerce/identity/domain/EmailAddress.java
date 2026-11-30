package com.example.ecommerce.identity.domain;

import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;

import java.util.Locale;
import java.util.regex.Pattern;

/** Email value object: normalises to lowercase and rejects structurally invalid input. */
public record EmailAddress(String value) {

    private static final Pattern SHAPE = Pattern.compile("^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$");

    public EmailAddress {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "email.required");
        }
        value = value.trim().toLowerCase(Locale.ROOT);
        if (value.length() > 254 || !SHAPE.matcher(value).matches()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, "email.invalid");
        }
    }

    public static EmailAddress of(String value) {
        return new EmailAddress(value);
    }
}
