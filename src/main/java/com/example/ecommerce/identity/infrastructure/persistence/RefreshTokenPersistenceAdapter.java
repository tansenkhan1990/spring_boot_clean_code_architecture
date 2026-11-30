package com.example.ecommerce.identity.infrastructure.persistence;

import com.example.ecommerce.identity.application.port.RefreshTokenRepository;
import com.example.ecommerce.identity.domain.RefreshToken;
import com.example.ecommerce.shared.domain.id.AccountId;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class RefreshTokenPersistenceAdapter implements RefreshTokenRepository {

    private final RefreshTokenJpaRepository repository;

    public RefreshTokenPersistenceAdapter(RefreshTokenJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public void save(RefreshToken token) {
        RefreshTokenJpaEntity entity = repository.findById(token.id()).orElseGet(RefreshTokenJpaEntity::new);
        entity.setId(token.id());
        entity.setAccountId(token.accountId().value());
        entity.setTokenHash(token.tokenHash());
        entity.setFamilyId(token.familyId());
        entity.setIssuedAt(token.issuedAt());
        entity.setExpiresAt(token.expiresAt());
        entity.setRevokedAt(token.revokedAt());
        entity.setSupersededBy(token.supersededBy());
        repository.save(entity);
    }

    @Override
    public Optional<RefreshToken> findByHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(this::toDomain);
    }

    @Override
    public void markRotated(String tokenHash, UUID successorId, Instant now) {
        repository.findByTokenHash(tokenHash).ifPresent(entity -> {
            entity.setSupersededBy(successorId);
            entity.setRevokedAt(now);
            repository.save(entity);
        });
    }

    @Override
    public void revokeFamily(UUID familyId, Instant now) {
        repository.revokeFamily(familyId, now);
    }

    @Override
    public void revokeAllForAccount(AccountId accountId, Instant now) {
        repository.revokeAllForAccount(accountId.value(), now);
    }

    private RefreshToken toDomain(RefreshTokenJpaEntity entity) {
        return new RefreshToken(entity.getId(), new AccountId(entity.getAccountId()), entity.getTokenHash(),
                entity.getFamilyId(), entity.getIssuedAt(), entity.getExpiresAt(), entity.getRevokedAt(),
                entity.getSupersededBy());
    }
}
