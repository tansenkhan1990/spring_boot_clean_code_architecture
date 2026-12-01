package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CustomerId;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

/**
 * Reads the caller's identity from the validated token only.
 *
 * <p>The customer id is never taken from a path variable or request body: doing so would let any
 * authenticated customer act on another customer's cart, orders or payments.</p>
 */
public final class AuthenticatedCustomer {

    private static final String ADMIN_ROLE = "ROLE_ADMIN";

    private AuthenticatedCustomer() {
    }

    public static CustomerId customerId(Authentication authentication) {
        Jwt jwt = jwt(authentication);
        String value = jwt.getClaimAsString("customerId");
        if (value == null || value.isBlank()) {
            throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "token has no customer claim");
        }
        try {
            return new CustomerId(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "token customer claim is malformed");
        }
    }

    public static boolean isAdmin(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            if (ADMIN_ROLE.equals(authority.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    private static Jwt jwt(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken token) {
            return token.getToken();
        }
        throw new BusinessRuleViolation(ErrorCode.ACCESS_DENIED, "a bearer token is required");
    }
}
