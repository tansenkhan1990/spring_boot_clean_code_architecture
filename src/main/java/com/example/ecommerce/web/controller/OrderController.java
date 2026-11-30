package com.example.ecommerce.web.controller;

import com.example.ecommerce.order.api.OrderView;
import com.example.ecommerce.order.application.usecase.CancelOrder;
import com.example.ecommerce.order.application.usecase.GetOrder;
import com.example.ecommerce.order.application.usecase.ListCustomerOrders;
import com.example.ecommerce.shared.application.PageResult;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.web.dto.OrderResponse;
import com.example.ecommerce.web.dto.PageDto;
import com.example.ecommerce.web.error.ApiExceptionHandler;
import com.example.ecommerce.web.error.ProblemDetails;
import com.example.ecommerce.web.security.AuthenticatedCustomer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Order endpoints. Ownership is enforced inside the use case, not by the controller. */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private static final int MAX_PAGE_SIZE = 100;

    private final GetOrder getOrder;
    private final ListCustomerOrders listCustomerOrders;
    private final CancelOrder cancelOrder;

    public OrderController(GetOrder getOrder, ListCustomerOrders listCustomerOrders, CancelOrder cancelOrder) {
        this.getOrder = getOrder;
        this.listCustomerOrders = listCustomerOrders;
        this.cancelOrder = cancelOrder;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size, Authentication authentication,
                                  HttpServletRequest servletRequest) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            return ResponseEntity.badRequest().body(ProblemDetails.validation("invalid pagination",
                    Map.of("page", "must be >= 0", "size", "must be between 1 and " + MAX_PAGE_SIZE),
                    servletRequest.getRequestURI()));
        }
        return switch (listCustomerOrders.execute(AuthenticatedCustomer.customerId(authentication), page, size)) {
            case UseCaseResult.Success<PageResult<OrderView>> success ->
                    ResponseEntity.ok(PageDto.from(success.value(), OrderResponse::from));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<?> get(@PathVariable UUID orderId, Authentication authentication,
                                 HttpServletRequest servletRequest) {
        return switch (getOrder.execute(orderId, AuthenticatedCustomer.customerId(authentication),
                AuthenticatedCustomer.isAdmin(authentication))) {
            case UseCaseResult.Success<OrderView> success -> ResponseEntity.ok(OrderResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<?> cancel(@PathVariable UUID orderId, Authentication authentication,
                                    HttpServletRequest servletRequest) {
        return switch (cancelOrder.execute(orderId, AuthenticatedCustomer.customerId(authentication),
                AuthenticatedCustomer.isAdmin(authentication))) {
            case UseCaseResult.Success<OrderView> success -> ResponseEntity.ok(OrderResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }
}
