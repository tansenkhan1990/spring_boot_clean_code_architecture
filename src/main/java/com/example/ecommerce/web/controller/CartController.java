package com.example.ecommerce.web.controller;

import com.example.ecommerce.cart.api.CartSnapshot;
import com.example.ecommerce.cart.application.usecase.CartUseCases;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.domain.id.CartItemId;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.web.dto.CartResponse;
import com.example.ecommerce.web.error.ApiExceptionHandler;
import com.example.ecommerce.web.security.AuthenticatedCustomer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Cart endpoints. The cart always belongs to the token subject, never to a request parameter. */
@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final CartUseCases cartUseCases;

    public CartController(CartUseCases cartUseCases) {
        this.cartUseCases = cartUseCases;
    }

    public record AddItemRequest(@NotBlank String productId, @Min(1) @Max(99) int quantity) {
    }

    public record ChangeQuantityRequest(@Min(1) @Max(99) int quantity) {
    }

    @GetMapping
    public ResponseEntity<?> getCart(Authentication authentication, HttpServletRequest servletRequest) {
        return respond(cartUseCases.getOrCreate(AuthenticatedCustomer.customerId(authentication)),
                servletRequest, HttpStatus.OK);
    }

    @PostMapping("/items")
    public ResponseEntity<?> addItem(@Valid @RequestBody AddItemRequest request, Authentication authentication,
                                     HttpServletRequest servletRequest) {
        ProductId productId = new ProductId(parseUuid(request.productId(), "productId"));
        return respond(cartUseCases.addItem(AuthenticatedCustomer.customerId(authentication), productId,
                request.quantity()), servletRequest, HttpStatus.CREATED);
    }

    @PatchMapping("/items/{itemId}")
    public ResponseEntity<?> changeQuantity(@PathVariable UUID itemId,
                                            @Valid @RequestBody ChangeQuantityRequest request,
                                            Authentication authentication, HttpServletRequest servletRequest) {
        return respond(cartUseCases.changeQuantity(AuthenticatedCustomer.customerId(authentication),
                new CartItemId(itemId), request.quantity()), servletRequest, HttpStatus.OK);
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<?> removeItem(@PathVariable UUID itemId, Authentication authentication,
                                        HttpServletRequest servletRequest) {
        return respond(cartUseCases.removeItem(AuthenticatedCustomer.customerId(authentication),
                new CartItemId(itemId)), servletRequest, HttpStatus.OK);
    }

    @DeleteMapping("/items")
    public ResponseEntity<?> clear(Authentication authentication, HttpServletRequest servletRequest) {
        return respond(cartUseCases.clear(AuthenticatedCustomer.customerId(authentication)), servletRequest,
                HttpStatus.OK);
    }

    private ResponseEntity<?> respond(UseCaseResult<CartSnapshot> result, HttpServletRequest servletRequest,
                                      HttpStatus successStatus) {
        return switch (result) {
            case UseCaseResult.Success<CartSnapshot> success ->
                    ResponseEntity.status(successStatus).body(CartResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new com.example.ecommerce.shared.domain.BusinessRuleViolation(
                    com.example.ecommerce.shared.domain.ErrorCode.VALIDATION_FAILED, field + " must be a UUID");
        }
    }
}
