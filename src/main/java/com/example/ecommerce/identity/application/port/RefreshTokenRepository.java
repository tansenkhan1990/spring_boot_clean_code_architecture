package com.example.ecommerce.identity.application.port;

import com.example.ecommerce.identity.domain.RefreshToken;
import com.example.ecommerce.shared.domain.id.AccountId;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {

    void save(RefreshToken token);

    Optional<RefreshToken> findByHash(String tokenHash);

    /** Marks the token as rotated and links the successor, in one update. */
    void markRotated(String tokenHash, UUID successorId, Instant now);

    /** Revokes every token in a family (used when reuse is detected or the user logs out). */
    void revokeFamily(UUID familyId, Instant now);

    void revokeAllForAccount(AccountId accountId, Instant now);
}
