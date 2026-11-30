package com.example.ecommerce.identity.infrastructure.security;

import com.example.ecommerce.identity.application.port.PasswordHasher;
import com.example.ecommerce.identity.domain.PasswordHash;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Objects;

/** Delegates password hashing to the configured Spring Security encoder (BCrypt by default). */
public final class SpringPasswordHasher implements PasswordHasher {

    private final PasswordEncoder encoder;

    public SpringPasswordHasher(PasswordEncoder encoder) {
        this.encoder = Objects.requireNonNull(encoder, "encoder");
    }

    @Override
    public PasswordHash hash(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("password.required");
        }
        return new PasswordHash(encoder.encode(rawPassword));
    }

    @Override
    public boolean matches(String rawPassword, PasswordHash encoded) {
        if (rawPassword == null || encoded == null) {
            return false;
        }
        return encoder.matches(rawPassword, encoded.value());
    }
}
