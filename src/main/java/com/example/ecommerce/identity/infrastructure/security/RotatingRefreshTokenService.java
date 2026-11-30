package com.example.ecommerce.identity.infrastructure.security;

import com.example.ecommerce.identity.application.port.RefreshTokenRepository;
import com.example.ecommerce.identity.application.port.RefreshTokenService;
import com.example.ecommerce.identity.domain.RefreshToken;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.domain.id.AccountId;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Opaque refresh tokens with rotation and reuse detection.
 *
 * <p>Only the SHA-256 hash of the token is stored, so a database leak does not yield usable
 * tokens. Presenting an already-rotated token is treated as theft: the whole family is revoked
 * rather than just the presented token.</p>
 */
public final class RotatingRefreshTokenService implements RefreshTokenService {

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final Duration refreshTokenTtl;
    private final SecureRandom random = new SecureRandom();

    public RotatingRefreshTokenService(RefreshTokenRepository repository, IdGenerator idGenerator, Clock clock,
                                       Duration refreshTokenTtl) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.refreshTokenTtl = Objects.requireNonNull(refreshTokenTtl, "refreshTokenTtl");
    }

    @Override
    public IssuedRefreshToken issue(AccountId accountId, Instant now) {
        return issueInFamily(accountId, idGenerator.nextId(), now).token();
    }

    @Override
    public RotationOutcome rotate(String rawToken, Instant now) {
        if (rawToken == null || rawToken.isBlank()) {
            return new RotationOutcome.Unknown();
        }
        Optional<RefreshToken> found = repository.findByHash(hash(rawToken));
        if (found.isEmpty()) {
            return new RotationOutcome.Unknown();
        }
        RefreshToken token = found.get();
        if (token.isExpired(now)) {
            return new RotationOutcome.Expired();
        }
        if (!token.isActive(now)) {
            // A rotated or revoked token was replayed: assume compromise and kill the family.
            repository.revokeFamily(token.familyId(), now);
            return new RotationOutcome.Reused();
        }
        Issued issued = issueInFamily(token.accountId(), token.familyId(), now);
        repository.markRotated(token.tokenHash(), issued.id(), now);
        return new RotationOutcome.Rotated(token.accountId(), issued.token());
    }

    @Override
    public void revoke(String rawToken, Instant now) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repository.findByHash(hash(rawToken))
                .ifPresent(token -> repository.revokeFamily(token.familyId(), now));
    }

    @Override
    public void revokeAllForAccount(AccountId accountId, Instant now) {
        repository.revokeAllForAccount(accountId, now);
    }

    private Issued issueInFamily(AccountId accountId, UUID familyId, Instant now) {
        String rawToken = newRawToken();
        UUID id = idGenerator.nextId();
        Instant expiresAt = now.plus(refreshTokenTtl);
        repository.save(new RefreshToken(id, accountId, hash(rawToken), familyId, now, expiresAt, null, null));
        return new Issued(id, new IssuedRefreshToken(rawToken,
                Math.max(0, expiresAt.getEpochSecond() - now.getEpochSecond())));
    }

    /** The stored id is needed to link the rotated token to its successor. */
    private record Issued(UUID id, IssuedRefreshToken token) {
    }

    private String newRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
