package com.example.ecommerce.identity.application.usecase;

import com.example.ecommerce.identity.application.port.RefreshTokenService;
import com.example.ecommerce.shared.application.port.Clock;

public final class Logout {

    private final RefreshTokenService refreshTokens;
    private final Clock clock;

    public Logout(RefreshTokenService refreshTokens, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    public void execute(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokens.revoke(rawRefreshToken, clock.now());
        }
    }
}
