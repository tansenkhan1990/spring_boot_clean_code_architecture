package com.example.ecommerce.checkout.infrastructure.web;

import com.example.ecommerce.checkout.api.CheckoutResponse;
import com.example.ecommerce.checkout.application.CheckoutUseCase;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.infrastructure.web.ApiExceptionHandler;
import com.example.ecommerce.shared.infrastructure.web.AuthenticatedCustomer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Checkout endpoint.
 *
 * <p>The use case returns a status and a canonical JSON body rather than a DTO: the body is stored
 * with the idempotency record, so a replay must return the original bytes. The controller therefore
 * passes the body through untouched instead of re-serialising it.</p>
 */
@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {

    private final CheckoutUseCase checkoutUseCase;

    public CheckoutController(CheckoutUseCase checkoutUseCase) {
        this.checkoutUseCase = checkoutUseCase;
    }

    public record CheckoutRequest(@Min(0) Long expectedCartVersion) {
    }

    @PostMapping
    public ResponseEntity<?> checkout(@RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
                                      @Valid @RequestBody(required = false) CheckoutRequest request,
                                      Authentication authentication, HttpServletRequest servletRequest) {
        Long expectedCartVersion = request == null ? null : request.expectedCartVersion();
        return switch (checkoutUseCase.execute(AuthenticatedCustomer.customerId(authentication), idempotencyKey,
                expectedCartVersion)) {
            case UseCaseResult.Success<CheckoutResponse> success -> ResponseEntity
                    .status(success.value().httpStatus())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(success.value().jsonBody());
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }
}
