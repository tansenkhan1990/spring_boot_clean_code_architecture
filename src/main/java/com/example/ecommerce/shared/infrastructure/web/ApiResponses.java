package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.application.UseCaseResult;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.net.URI;
import java.util.function.Function;

/**
 * Maps a use-case outcome to an HTTP response. Keeping this here means controllers contain no
 * status/error plumbing, only routing, validation and delegation.
 */
public final class ApiResponses {

    private ApiResponses() {
    }

    public static <T> ResponseEntity<?> ok(UseCaseResult<T> result, Function<T, ?> mapper,
                                           HttpServletRequest request) {
        return respond(result, HttpStatus.OK, mapper, request);
    }

    public static <T> ResponseEntity<?> created(UseCaseResult<T> result, Function<T, ?> mapper,
                                                HttpServletRequest request) {
        return respond(result, HttpStatus.CREATED, mapper, request);
    }

    public static <T> ResponseEntity<?> created(UseCaseResult<T> result, Function<T, URI> location,
                                                Function<T, ?> mapper, HttpServletRequest request) {
        return switch (result) {
            case UseCaseResult.Success<T> success -> ResponseEntity.created(location.apply(success.value()))
                    .body(mapper.apply(success.value()));
            case UseCaseResult.Failure<?> failure -> ApiExceptionHandler.fromFailure(failure, request.getRequestURI());
        };
    }

    public static <T> ResponseEntity<?> respond(UseCaseResult<T> result, HttpStatus status,
                                                Function<T, ?> mapper, HttpServletRequest request) {
        return switch (result) {
            case UseCaseResult.Success<T> success ->
                    ResponseEntity.status(status).body(mapper.apply(success.value()));
            case UseCaseResult.Failure<?> failure -> ApiExceptionHandler.fromFailure(failure, request.getRequestURI());
        };
    }

    /** Uses the status the returned value itself decides, e.g. 200 vs 202 for a payment outcome. */
    public static <T> ResponseEntity<?> respondWith(UseCaseResult<T> result, Function<T, HttpStatus> status,
                                                    Function<T, ?> mapper, HttpServletRequest request) {
        return switch (result) {
            case UseCaseResult.Success<T> success ->
                    ResponseEntity.status(status.apply(success.value())).body(mapper.apply(success.value()));
            case UseCaseResult.Failure<?> failure -> ApiExceptionHandler.fromFailure(failure, request.getRequestURI());
        };
    }

    public static ResponseEntity<?> noBody(UseCaseResult<Void> result, HttpStatus status,
                                           HttpServletRequest request) {
        return switch (result) {
            case UseCaseResult.Success<Void> _ -> ResponseEntity.status(status).build();
            case UseCaseResult.Failure<?> failure -> ApiExceptionHandler.fromFailure(failure, request.getRequestURI());
        };
    }

    public static ResponseEntity<?> noContent(UseCaseResult<Void> result, HttpServletRequest request) {
        return switch (result) {
            case UseCaseResult.Success<Void> _ -> ResponseEntity.status(HttpStatus.NO_CONTENT).build();
            case UseCaseResult.Failure<?> failure -> ApiExceptionHandler.fromFailure(failure, request.getRequestURI());
        };
    }
}
