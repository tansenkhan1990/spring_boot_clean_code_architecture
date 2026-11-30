package com.example.ecommerce.identity.application.port;

import com.example.ecommerce.identity.domain.PasswordHash;

public interface PasswordHasher {

    PasswordHash hash(String rawPassword);

    boolean matches(String rawPassword, PasswordHash encoded);
}
