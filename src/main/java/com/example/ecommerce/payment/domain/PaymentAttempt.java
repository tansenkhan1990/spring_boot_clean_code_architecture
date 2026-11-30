package com.example.ecommerce.payment.domain;

import java.time.Instant;
import java.util.UUID;

/** One call to the provider. Attempts are audit records: they are never mutated after finishing. */
public record PaymentAttempt(UUID id, int attemptNumber, AttemptOutcome outcome, String providerReference,
                             String failureCode, Instant startedAt, Instant finishedAt) {
}
