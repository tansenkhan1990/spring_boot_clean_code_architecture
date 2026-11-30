package com.example.ecommerce.shared.application;

import com.example.ecommerce.shared.domain.ErrorCode;

import java.util.Map;

/**
 * Outcome of a use case. Expected business failures are values, not exceptions; unexpected
 * technical failures remain exceptions and are never converted into a {@link Failure}.
 */
public sealed interface UseCaseResult<T> {

    record Success<T>(T value) implements UseCaseResult<T> {
    }

    record Failure<T>(ErrorCode code, String detail, Map<String, String> errors) implements UseCaseResult<T> {
    }

    static <T> UseCaseResult<T> ok(T value) {
        return new Success<>(value);
    }

    static <T> UseCaseResult<T> fail(ErrorCode code, String detail) {
        return new Failure<>(code, detail, Map.of());
    }

    static <T> UseCaseResult<T> fail(ErrorCode code, String detail, Map<String, String> errors) {
        return new Failure<>(code, detail, errors);
    }

    default boolean isSuccess() {
        return this instanceof Success<?>;
    }

    @SuppressWarnings("unchecked")
    default T value() {
        if (this instanceof Success<?> success) {
            return (T) success.value();
        }
        Failure<T> failure = (Failure<T>) this;
        throw new IllegalStateException("use case failed: " + failure.code() + " " + failure.detail());
    }
}
