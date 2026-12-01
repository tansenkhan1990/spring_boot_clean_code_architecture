package com.example.ecommerce.shared.infrastructure.web;

import java.util.Map;

/**
 * A request that is syntactically well-formed but semantically invalid at the boundary (an
 * out-of-range page, an unknown sort field). It carries the field-level errors the RFC 9457
 * contract exposes, so controllers can reject input without building problem details themselves.
 */
public final class BadRequestException extends RuntimeException {

    private final Map<String, String> errors;

    public BadRequestException(String detail, Map<String, String> errors) {
        super(detail);
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> errors() {
        return errors;
    }
}
