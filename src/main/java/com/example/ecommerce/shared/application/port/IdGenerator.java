package com.example.ecommerce.shared.application.port;

import java.util.UUID;

/** Identifier generation is a port: the domain never calls UUID.randomUUID(). */
public interface IdGenerator {

    UUID nextId();
}
