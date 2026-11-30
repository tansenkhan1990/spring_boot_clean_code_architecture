package com.example.ecommerce.identity.application.port;

import com.example.ecommerce.shared.domain.id.AccountId;

/**
 * Issues and rotates opaque refresh tokens. The implementation owns random generation, hashing
 * and persistence; the application only sees outcomes.
 */
public interface RefreshTokenService {

    IssuedRefreshToken issue(AccountId accountId, java.time.Instant now);

    RotationOutcome rotate(String rawToken, java.time.Instant now);

    void revoke(String rawToken, java.time.Instant now);

    void revokeAllForAccount(AccountId accountId, java.time.Instant now);

    record IssuedRefreshToken(String rawToken, long expiresInSeconds) {
    }

    sealed interface RotationOutcome {

        record Rotated(AccountId accountId, IssuedRefreshToken token) implements RotationOutcome {
        }

        /** A superseded or revoked token was presented: the family is revoked as a safety measure. */
        record Reused() implements RotationOutcome {
        }

        record Expired() implements RotationOutcome {
        }

        record Unknown() implements RotationOutcome {
        }
    }
}
