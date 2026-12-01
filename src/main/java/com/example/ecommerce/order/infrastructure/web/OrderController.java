package com.example.ecommerce.order.infrastructure.web;

import com.example.ecommerce.order.application.usecase.CancelOrder;
import com.example.ecommerce.order.application.usecase.GetOrder;
import com.example.ecommerce.order.application.usecase.ListCustomerOrders;
import com.example.ecommerce.shared.infrastructure.web.ApiResponses;
import com.example.ecommerce.shared.infrastructure.web.AuthenticatedCustomer;
import com.example.ecommerce.shared.infrastructure.web.PageDto;
import com.example.ecommerce.shared.infrastructure.web.ProblemDetails;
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
        return ApiResponses.ok(
                listCustomerOrders.execute(AuthenticatedCustomer.customerId(authentication), page, size),
                result -> PageDto.from(result, OrderResponse::from), servletRequest);
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<?> get(@PathVariable UUID orderId, Authentication authentication,
                                 HttpServletRequest servletRequest) {
        return ApiResponses.ok(
                getOrder.execute(orderId, AuthenticatedCustomer.customerId(authentication),
                        AuthenticatedCustomer.isAdmin(authentication)),
                OrderResponse::from, servletRequest);
    }

    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<?> cancel(@PathVariable UUID orderId, Authentication authentication,
                                    HttpServletRequest servletRequest) {
        return ApiResponses.ok(
                cancelOrder.execute(orderId, AuthenticatedCustomer.customerId(authentication),
                        AuthenticatedCustomer.isAdmin(authentication)),
                OrderResponse::from, servletRequest);
    }
}
