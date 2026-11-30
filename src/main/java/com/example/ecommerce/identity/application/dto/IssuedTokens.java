package com.example.ecommerce.identity.application.dto;

public record IssuedTokens(
        String accessToken,
        String refreshToken,
        long accessExpiresInSeconds,
        long refreshExpiresInSeconds) {
}
