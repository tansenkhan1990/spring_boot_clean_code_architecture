package com.example.ecommerce.identity.domain;

import com.example.ecommerce.shared.domain.id.AccountId;

import java.time.Instant;
import java.util.UUID;

/**
 * A stored refresh-token record. Only the hash is persisted; rotation links a token to its
 * successor so that reuse of a rotated token can revoke the whole family.
 */
public record RefreshToken(
        UUID id,
        AccountId accountId,
        String tokenHash,
        UUID familyId,
        Instant issuedAt,
        Instant expiresAt,
        Instant revokedAt,
        UUID supersededBy) {

    public boolean isActive(Instant now) {
        return revokedAt == null && supersededBy == null && expiresAt.isAfter(now);
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }
}
