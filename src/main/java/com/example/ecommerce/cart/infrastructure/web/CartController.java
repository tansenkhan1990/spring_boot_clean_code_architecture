package com.example.ecommerce.cart.infrastructure.web;

import com.example.ecommerce.cart.api.CartSnapshot;
import com.example.ecommerce.cart.application.usecase.CartUseCases;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.domain.id.CartItemId;
import com.example.ecommerce.shared.domain.id.ProductId;
import com.example.ecommerce.shared.infrastructure.web.ApiResponses;
import com.example.ecommerce.shared.infrastructure.web.AuthenticatedCustomer;
import com.example.ecommerce.shared.infrastructure.web.HttpValues;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
        UseCaseResult<CartSnapshot> result =
                cartUseCases.getOrCreate(AuthenticatedCustomer.customerId(authentication));
        return ApiResponses.ok(result, CartResponse::from, servletRequest);
    }

    @PostMapping("/items")
    public ResponseEntity<?> addItem(@Valid @RequestBody AddItemRequest request, Authentication authentication,
                                     HttpServletRequest servletRequest) {
        ProductId productId = new ProductId(HttpValues.uuid(request.productId(), "productId"));
        return ApiResponses.created(
                cartUseCases.addItem(AuthenticatedCustomer.customerId(authentication), productId,
                        request.quantity()),
                CartResponse::from, servletRequest);
    }

    @PatchMapping("/items/{itemId}")
    public ResponseEntity<?> changeQuantity(@PathVariable UUID itemId,
                                            @Valid @RequestBody ChangeQuantityRequest request,
                                            Authentication authentication, HttpServletRequest servletRequest) {
        return ApiResponses.ok(
                cartUseCases.changeQuantity(AuthenticatedCustomer.customerId(authentication),
                        new CartItemId(itemId), request.quantity()),
                CartResponse::from, servletRequest);
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<?> removeItem(@PathVariable UUID itemId, Authentication authentication,
                                        HttpServletRequest servletRequest) {
        return ApiResponses.ok(
                cartUseCases.removeItem(AuthenticatedCustomer.customerId(authentication), new CartItemId(itemId)),
                CartResponse::from, servletRequest);
    }

    @DeleteMapping("/items")
    public ResponseEntity<?> clear(Authentication authentication, HttpServletRequest servletRequest) {
        return ApiResponses.ok(cartUseCases.clear(AuthenticatedCustomer.customerId(authentication)),
                CartResponse::from, servletRequest);
    }
}
