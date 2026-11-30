package com.example.ecommerce.web.dto;

import com.example.ecommerce.identity.application.dto.IssuedTokens;

public record TokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String refreshToken,
        long refreshExpiresIn) {

    public static TokenResponse from(IssuedTokens tokens) {
        return new TokenResponse(tokens.accessToken(), "Bearer", tokens.accessExpiresInSeconds(),
                tokens.refreshToken(), tokens.refreshExpiresInSeconds());
    }
}
