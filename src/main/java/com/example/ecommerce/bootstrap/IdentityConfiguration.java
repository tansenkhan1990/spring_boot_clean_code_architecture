package com.example.ecommerce.bootstrap;

import com.example.ecommerce.customer.application.CustomerDirectoryService;
import com.example.ecommerce.customer.application.port.CustomerRepository;
import com.example.ecommerce.customer.infrastructure.persistence.CustomerJpaRepository;
import com.example.ecommerce.customer.infrastructure.persistence.CustomerPersistenceAdapter;
import com.example.ecommerce.identity.application.port.AccountRepository;
import com.example.ecommerce.identity.application.port.PasswordHasher;
import com.example.ecommerce.identity.application.port.RefreshTokenRepository;
import com.example.ecommerce.identity.application.port.RefreshTokenService;
import com.example.ecommerce.identity.application.port.TokenService;
import com.example.ecommerce.identity.application.usecase.AuthenticateCustomer;
import com.example.ecommerce.identity.application.usecase.Logout;
import com.example.ecommerce.identity.application.usecase.RefreshAccessToken;
import com.example.ecommerce.identity.application.usecase.RegisterCustomer;
import com.example.ecommerce.identity.infrastructure.persistence.AccountJpaRepository;
import com.example.ecommerce.identity.infrastructure.persistence.AccountPersistenceAdapter;
import com.example.ecommerce.identity.infrastructure.persistence.RefreshTokenJpaRepository;
import com.example.ecommerce.identity.infrastructure.persistence.RefreshTokenPersistenceAdapter;
import com.example.ecommerce.identity.infrastructure.security.JwtTokenService;
import com.example.ecommerce.identity.infrastructure.security.RotatingRefreshTokenService;
import com.example.ecommerce.identity.infrastructure.security.SpringPasswordHasher;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.OutboxStore;
import com.example.ecommerce.shared.application.port.RateLimiter;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

/** Wires the identity and customer modules. */
@Configuration(proxyBeanMethods = false)
public class IdentityConfiguration {

    @Bean
    public AccountRepository accountRepository(AccountJpaRepository repository, OutboxStore outboxStore) {
        return new AccountPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public RefreshTokenRepository refreshTokenRepository(RefreshTokenJpaRepository repository) {
        return new RefreshTokenPersistenceAdapter(repository);
    }

    @Bean
    public CustomerRepository customerRepository(CustomerJpaRepository repository, OutboxStore outboxStore) {
        return new CustomerPersistenceAdapter(repository, outboxStore);
    }

    @Bean
    public CustomerDirectoryService customerDirectoryService(CustomerRepository customerRepository,
                                                             IdGenerator idGenerator) {
        return new CustomerDirectoryService(customerRepository, idGenerator);
    }

    @Bean
    public PasswordHasher passwordHasher(PasswordEncoder passwordEncoder) {
        return new SpringPasswordHasher(passwordEncoder);
    }

    @Bean
    public TokenService tokenService(JwtEncoder jwtEncoder, AppProperties properties) {
        return new JwtTokenService(jwtEncoder, properties.jwt().issuer(), properties.jwt().audience(),
                properties.jwt().accessTokenTtl());
    }

    @Bean
    public RefreshTokenService refreshTokenService(RefreshTokenRepository refreshTokenRepository,
                                                   IdGenerator idGenerator, Clock clock,
                                                   AppProperties properties) {
        return new RotatingRefreshTokenService(refreshTokenRepository, idGenerator, clock,
                properties.jwt().refreshTokenTtl());
    }

    @Bean
    public RegisterCustomer registerCustomer(AccountRepository accountRepository,
                                             CustomerDirectoryService customerDirectoryService,
                                             PasswordHasher passwordHasher, UnitOfWork unitOfWork,
                                             IdGenerator idGenerator, Clock clock) {
        return new RegisterCustomer(accountRepository, customerDirectoryService, passwordHasher, unitOfWork,
                idGenerator, clock);
    }

    @Bean
    public AuthenticateCustomer authenticateCustomer(AccountRepository accountRepository,
                                                     CustomerDirectoryService customerDirectoryService,
                                                     PasswordHasher passwordHasher, TokenService tokenService,
                                                     RefreshTokenService refreshTokenService,
                                                     RateLimiter rateLimiter, UnitOfWork unitOfWork, Clock clock) {
        return new AuthenticateCustomer(accountRepository, customerDirectoryService, passwordHasher,
                tokenService, refreshTokenService, rateLimiter, unitOfWork, clock);
    }

    @Bean
    public RefreshAccessToken refreshAccessToken(AccountRepository accountRepository,
                                                 CustomerDirectoryService customerDirectoryService,
                                                 RefreshTokenService refreshTokenService,
                                                 TokenService tokenService, Clock clock) {
        return new RefreshAccessToken(accountRepository, customerDirectoryService, refreshTokenService,
                tokenService, clock);
    }

    @Bean
    public Logout logout(RefreshTokenService refreshTokenService, Clock clock) {
        return new Logout(refreshTokenService, clock);
    }
}
