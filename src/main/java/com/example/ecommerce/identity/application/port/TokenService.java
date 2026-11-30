package com.example.ecommerce.identity.application.port;

import com.example.ecommerce.identity.domain.Role;
import com.example.ecommerce.shared.domain.id.AccountId;
import com.example.ecommerce.shared.domain.id.CustomerId;

import java.time.Instant;
import java.util.Set;

public interface TokenService {

    IssuedAccessToken issue(AccountId accountId, CustomerId customerId, Set<Role> roles, Instant now);

    record IssuedAccessToken(String token, Instant expiresAt) {

        public long expiresInSeconds(Instant now) {
            return Math.max(0, expiresAt.getEpochSecond() - now.getEpochSecond());
        }
    }
}
