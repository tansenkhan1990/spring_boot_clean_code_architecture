package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.application.PersistenceConflictException;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.InvariantViolation;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Translates every failure that can reach the HTTP boundary into the RFC 9457 contract.
 *
 * <p>Expected domain failures are logged at debug: they are normal outcomes, not incidents.
 * Unexpected exceptions are logged with a stack trace and answered with a generic 500 so no
 * internal detail leaks to the caller.</p>
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(BusinessRuleViolation.class)
    public ResponseEntity<ProblemDetail> handleBusinessRule(BusinessRuleViolation violation,
                                                            HttpServletRequest request) {
        log.debug("business rule violation code={} path={}", violation.code(), request.getRequestURI());
        return respond(ProblemDetails.of(violation.code(), violation.detail(), request.getRequestURI()));
    }

    @ExceptionHandler(InvariantViolation.class)
    public ResponseEntity<ProblemDetail> handleInvariant(InvariantViolation violation,
                                                         HttpServletRequest request) {
        // An invariant violation means the aggregate was driven into an impossible state: a bug.
        log.error("invariant violation path={}", request.getRequestURI(), violation);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "the request could not be completed");
        problem.setTitle("Internal Server Error");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", "INTERNAL_ERROR");
        return respond(problem);
    }

    @ExceptionHandler(PersistenceConflictException.class)
    public ResponseEntity<ProblemDetail> handleConflict(PersistenceConflictException conflict,
                                                        HttpServletRequest request) {
        log.debug("persistence conflict constraint={} path={}", conflict.constraint(), request.getRequestURI());
        return respond(ProblemDetails.of(ErrorCode.VALIDATION_FAILED,
                "the request conflicts with existing data", request.getRequestURI()));
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ProblemDetail> handleBadRequest(BadRequestException badRequest,
                                                          HttpServletRequest request) {
        log.debug("bad request path={} errors={}", request.getRequestURI(), badRequest.errors());
        return respond(ProblemDetails.validation(badRequest.getMessage(), badRequest.errors(),
                request.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException invalid,
                                                          HttpServletRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        invalid.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage() == null
                        ? "is invalid" : error.getDefaultMessage()));
        return respond(ProblemDetails.validation("request validation failed", errors, request.getRequestURI()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadable(HttpMessageNotReadableException unreadable,
                                                          HttpServletRequest request) {
        log.debug("unreadable body path={} error={}", request.getRequestURI(), unreadable.getMessage());
        return respond(ProblemDetails.of(ErrorCode.VALIDATION_FAILED,
                "request body is missing or malformed", request.getRequestURI()));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ProblemDetail> handleMissingHeader(MissingRequestHeaderException missing,
                                                             HttpServletRequest request) {
        return respond(ProblemDetails.validation("required header is missing",
                Map.of(missing.getHeaderName(), "is required"), request.getRequestURI()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException mismatch,
                                                            HttpServletRequest request) {
        return respond(ProblemDetails.validation("request parameter has the wrong type",
                Map.of(mismatch.getName(), "is invalid"), request.getRequestURI()));
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(NoHandlerFoundException notFound,
                                                        HttpServletRequest request) {
        return notFound(request);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoResource(
            org.springframework.web.servlet.resource.NoResourceFoundException notFound,
            HttpServletRequest request) {
        // A path that matches no handler is a 404, not a server error: without this the catch-all
        // below would answer 500 and log a stack trace for every typo and scanner probe.
        return notFound(request);
    }

    private ResponseEntity<ProblemDetail> notFound(HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "no such endpoint");
        problem.setTitle("Not Found");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", "NOT_FOUND");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception unexpected, HttpServletRequest request) {
        log.error("unhandled exception path={}", request.getRequestURI(), unexpected);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "the request could not be completed");
        problem.setTitle("Internal Server Error");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", "INTERNAL_ERROR");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
    }

    private ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    /** Renders a use-case failure with the status the use case itself chose, when it chose one. */
    public static ResponseEntity<ProblemDetail> fromFailure(UseCaseResult.Failure<?> failure, String instance) {
        return ResponseEntity.status(ErrorCodeStatus.of(failure.code()))
                .body(ProblemDetails.of(failure, instance));
    }
}
