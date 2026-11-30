package com.example.ecommerce.identity.application.dto;

import java.util.UUID;

public record RegisteredAccount(UUID accountId, UUID customerId, String email) {
}
