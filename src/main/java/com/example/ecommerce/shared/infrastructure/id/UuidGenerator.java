package com.example.ecommerce.shared.infrastructure.id;

import com.example.ecommerce.shared.application.port.IdGenerator;

import java.util.UUID;

public final class UuidGenerator implements IdGenerator {

    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }
}
