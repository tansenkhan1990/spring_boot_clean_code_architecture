package com.example.ecommerce.identity.application.usecase;

import com.example.ecommerce.customer.api.CustomerDirectory;
import com.example.ecommerce.customer.api.CustomerProfile;
import com.example.ecommerce.identity.application.dto.IssuedTokens;
import com.example.ecommerce.identity.application.port.AccountRepository;
import com.example.ecommerce.identity.application.port.RefreshTokenService;
import com.example.ecommerce.identity.application.port.TokenService;
import com.example.ecommerce.identity.domain.Account;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.domain.ErrorCode;

import java.time.Instant;
import java.util.Optional;

public final class RefreshAccessToken {

    private final AccountRepository accounts;
    private final CustomerDirectory customers;
    private final RefreshTokenService refreshTokens;
    private final TokenService tokens;
    private final Clock clock;

    public RefreshAccessToken(AccountRepository accounts, CustomerDirectory customers,
                              RefreshTokenService refreshTokens, TokenService tokens, Clock clock) {
        this.accounts = accounts;
        this.customers = customers;
        this.refreshTokens = refreshTokens;
        this.tokens = tokens;
        this.clock = clock;
    }

    public UseCaseResult<IssuedTokens> execute(String rawRefreshToken) {
        Instant now = clock.now();
        return switch (refreshTokens.rotate(rawRefreshToken, now)) {
            case RefreshTokenService.RotationOutcome.Rotated rotated -> {
                Optional<Account> account = accounts.findById(rotated.accountId());
                if (account.isEmpty()) {
                    yield UseCaseResult.fail(ErrorCode.INVALID_REFRESH_TOKEN, "token subject no longer exists");
                }
                CustomerProfile profile = customers.requireByAccountId(rotated.accountId());
                TokenService.IssuedAccessToken access =
                        tokens.issue(account.get().id(), profile.customerId(), account.get().roles(), now);
                yield UseCaseResult.ok(new IssuedTokens(access.token(), rotated.token().rawToken(),
                        access.expiresInSeconds(now), rotated.token().expiresInSeconds()));
            }
            case RefreshTokenService.RotationOutcome.Reused ignored ->
                    UseCaseResult.fail(ErrorCode.REFRESH_TOKEN_REUSED, "refresh token reuse detected; sessions revoked");
            case RefreshTokenService.RotationOutcome.Expired ignored ->
                    UseCaseResult.fail(ErrorCode.INVALID_REFRESH_TOKEN, "refresh token expired");
            case RefreshTokenService.RotationOutcome.Unknown ignored ->
                    UseCaseResult.fail(ErrorCode.INVALID_REFRESH_TOKEN, "refresh token is not valid");
        };
    }
}
