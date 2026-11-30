package com.example.ecommerce.identity.infrastructure.security;

import com.example.ecommerce.identity.application.port.TokenService;
import com.example.ecommerce.identity.domain.Role;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Issues RS256 access tokens through Spring Security's {@link JwtEncoder}. The customer id is a
 * claim so the web layer never has to look it up per request, and roles are emitted as the
 * {@code roles} claim that the converter turns into authorities.
 */
public final class JwtTokenService implements TokenService {

    private final JwtEncoder encoder;
    private final String issuer;
    private final String audience;
    private final Duration accessTokenTtl;

    public JwtTokenService(JwtEncoder encoder, String issuer, String audience, Duration accessTokenTtl) {
        this.encoder = Objects.requireNonNull(encoder, "encoder");
        this.issuer = Objects.requireNonNull(issuer, "issuer");
        this.audience = Objects.requireNonNull(audience, "audience");
        this.accessTokenTtl = Objects.requireNonNull(accessTokenTtl, "accessTokenTtl");
    }

    @Override
    public IssuedAccessToken issue(AccountId accountId, CustomerId customerId, Set<Role> roles, Instant now) {
        Instant expiresAt = now.plus(accessTokenTtl);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .subject(accountId.value().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("customerId", customerId.value().toString())
                .claim("roles", roles.stream().map(role -> role.name()).sorted().toList())
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        return new IssuedAccessToken(token, expiresAt);
    }
}
