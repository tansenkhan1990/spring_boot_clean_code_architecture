package com.example.ecommerce.identity.domain;

import java.util.Objects;

/** An already-encoded password. Its {@code toString} is masked so it cannot leak into logs. */
public record PasswordHash(String value) {

    public PasswordHash {
        Objects.requireNonNull(value, "passwordHash");
        if (value.isBlank()) {
            throw new IllegalArgumentException("passwordHash.blank");
        }
    }

    @Override
    public String toString() {
        return "PasswordHash{***}";
    }
}
