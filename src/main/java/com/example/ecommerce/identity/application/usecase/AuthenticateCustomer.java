package com.example.ecommerce.identity.application.usecase;

import com.example.ecommerce.customer.api.CustomerDirectory;
import com.example.ecommerce.customer.api.CustomerProfile;
import com.example.ecommerce.identity.application.dto.IssuedTokens;
import com.example.ecommerce.identity.application.port.AccountRepository;
import com.example.ecommerce.identity.application.port.PasswordHasher;
import com.example.ecommerce.identity.application.port.RefreshTokenService;
import com.example.ecommerce.identity.application.port.TokenService;
import com.example.ecommerce.identity.domain.Account;
import com.example.ecommerce.identity.domain.EmailAddress;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.RateLimiter;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Credential verification with rate limiting, account lockout and enumeration-resistant errors.
 * A dummy hash comparison keeps the response time for unknown emails close to the known-email path.
 */
public final class AuthenticateCustomer {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);
    private static final int RATE_LIMIT = 10;

    private final AccountRepository accounts;
    private final CustomerDirectory customers;
    private final PasswordHasher passwordHasher;
    private final TokenService tokens;
    private final RefreshTokenService refreshTokens;
    private final RateLimiter rateLimiter;
    private final UnitOfWork unitOfWork;
    private final Clock clock;
    private final String dummyHash;

    public AuthenticateCustomer(AccountRepository accounts, CustomerDirectory customers,
                                PasswordHasher passwordHasher, TokenService tokens,
                                RefreshTokenService refreshTokens, RateLimiter rateLimiter,
                                UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.customers = customers;
        this.passwordHasher = passwordHasher;
        this.tokens = tokens;
        this.refreshTokens = refreshTokens;
        this.rateLimiter = rateLimiter;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
        this.dummyHash = passwordHasher.hash("timing-equalizer-not-a-real-password").value();
    }

    public UseCaseResult<IssuedTokens> execute(String email, String rawPassword, String clientKey) {
        try {
            EmailAddress address = new EmailAddress(email);
            RateLimiter.RateLimitDecision decision =
                    rateLimiter.tryAcquire("login:" + address.value() + ":" + clientKey, RATE_LIMIT, RATE_WINDOW);
            if (!decision.allowed()) {
                return UseCaseResult.fail(ErrorCode.TOO_MANY_ATTEMPTS, "too many attempts, retry later");
            }

            Instant now = clock.now();
            Optional<Account> found = accounts.findByEmail(address);
            boolean matches = found
                    .map(account -> passwordHasher.matches(rawPassword, account.passwordHash()))
                    .orElseGet(() -> passwordHasher.matches(rawPassword, new com.example.ecommerce.identity.domain.PasswordHash(dummyHash)));

            if (found.isEmpty() || !matches) {
                found.ifPresent(account -> unitOfWork.runInTransaction(() -> {
                    account.recordFailedLogin(now, MAX_FAILED_ATTEMPTS, LOCK_DURATION);
                    accounts.save(account);
                }));
                return UseCaseResult.fail(ErrorCode.INVALID_CREDENTIALS, "invalid email or password");
            }

            Account account = found.get();
            account.ensureCanAuthenticate(now);
            CustomerProfile profile = customers.requireByAccountId(account.id());

            return unitOfWork.inTransaction(() -> {
                account.recordSuccessfulLogin(now);
                accounts.save(account);
                RefreshTokenService.IssuedRefreshToken refresh = refreshTokens.issue(account.id(), now);
                TokenService.IssuedAccessToken access =
                        tokens.issue(account.id(), profile.customerId(), account.roles(), now);
                return UseCaseResult.ok(new IssuedTokens(access.token(), refresh.rawToken(),
                        access.expiresInSeconds(now), refresh.expiresInSeconds()));
            });
        } catch (BusinessRuleViolation e) {
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }
}
