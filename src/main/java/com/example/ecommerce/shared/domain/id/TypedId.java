package com.example.ecommerce.shared.domain.id;

import java.util.Objects;
import java.util.UUID;

/** Base shape for typed identifiers: a UUID wrapper that cannot be confused with another id type. */
public interface TypedId {

    UUID value();

    static UUID require(UUID value, String type) {
        return Objects.requireNonNull(value, type + " id is required");
    }
}
