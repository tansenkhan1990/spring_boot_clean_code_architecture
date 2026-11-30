package com.example.ecommerce.payment.api;

/** Result of a provider authorization, expressed without exposing provider-specific types. */
public record AuthorizationOutcome(Kind kind, String providerReference, String failureCode, String reason) {

    public enum Kind {
        APPROVED,
        DECLINED,
        AMBIGUOUS,
        ERROR
    }

    public static AuthorizationOutcome approved(String providerReference) {
        return new AuthorizationOutcome(Kind.APPROVED, providerReference, null, null);
    }

    public static AuthorizationOutcome declined(String declineCode) {
        return new AuthorizationOutcome(Kind.DECLINED, null, declineCode, null);
    }

    public static AuthorizationOutcome ambiguous(String reason) {
        return new AuthorizationOutcome(Kind.AMBIGUOUS, null, null, reason);
    }

    public static AuthorizationOutcome error(String reason) {
        return new AuthorizationOutcome(Kind.ERROR, null, null, reason);
    }
}
