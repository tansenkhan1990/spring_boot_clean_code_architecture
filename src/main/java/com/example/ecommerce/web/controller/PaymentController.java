package com.example.ecommerce.web.controller;

import com.example.ecommerce.checkout.application.HandlePaymentWebhook;
import com.example.ecommerce.checkout.application.ReconcilePayments;
import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.payment.application.usecase.GetPayment;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.web.dto.PaymentResponse;
import com.example.ecommerce.web.error.ApiExceptionHandler;
import com.example.ecommerce.web.security.AuthenticatedCustomer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Payment endpoints.
 *
 * <p>The webhook handler takes the raw body as a {@code String} on purpose: the signature is
 * computed over the exact bytes the provider sent, so letting a message converter parse and
 * re-serialise the payload would break verification.</p>
 */
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final GetPayment getPayment;
    private final ReconcilePayments reconcilePayments;
    private final HandlePaymentWebhook handlePaymentWebhook;

    public PaymentController(GetPayment getPayment, ReconcilePayments reconcilePayments,
                             HandlePaymentWebhook handlePaymentWebhook) {
        this.getPayment = getPayment;
        this.reconcilePayments = reconcilePayments;
        this.handlePaymentWebhook = handlePaymentWebhook;
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<?> get(@PathVariable UUID paymentId, Authentication authentication,
                                 HttpServletRequest servletRequest) {
        return switch (getPayment.execute(paymentId, AuthenticatedCustomer.customerId(authentication),
                AuthenticatedCustomer.isAdmin(authentication))) {
            case UseCaseResult.Success<PaymentView> success ->
                    ResponseEntity.ok(PaymentResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    /**
     * Manual confirmation for simulator flows: asks the provider for the authoritative status and
     * applies it across the payment, order, stock and cart. It never assumes success.
     */
    @PostMapping("/{paymentId}/confirm")
    public ResponseEntity<?> confirm(@PathVariable UUID paymentId, Authentication authentication,
                                     HttpServletRequest servletRequest) {
        return switch (reconcilePayments.executeFor(paymentId, AuthenticatedCustomer.customerId(authentication),
                AuthenticatedCustomer.isAdmin(authentication))) {
            case UseCaseResult.Success<PaymentView> success -> {
                PaymentView payment = success.value();
                // A payment still awaiting an authoritative provider answer is accepted, not final.
                if ("PENDING".equals(payment.status()) || "REQUIRES_RECONCILIATION".equals(payment.status())) {
                    yield ResponseEntity.accepted().body(PaymentResponse.from(payment));
                }
                yield ResponseEntity.ok(PaymentResponse.from(payment));
            }
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PostMapping("/webhooks/{provider}")
    public ResponseEntity<?> webhook(@PathVariable String provider,
                                     @RequestBody(required = false) String rawBody,
                                     @RequestHeader(name = "X-Signature", required = false) String signature,
                                     @RequestHeader(name = "X-Event-Id", required = false) String eventId,
                                     @RequestHeader(name = "X-Payment-Reference", required = false) String reference,
                                     @RequestHeader(name = "X-Outcome", required = false) String outcome,
                                     @RequestHeader(name = "X-Timestamp", required = false) String timestamp,
                                     HttpServletRequest servletRequest) {
        PaymentWebhookVerifier.WebhookHeaders headers =
                new PaymentWebhookVerifier.WebhookHeaders(eventId, reference, outcome, timestamp);
        return switch (handlePaymentWebhook.execute(provider, rawBody, signature, headers)) {
            case UseCaseResult.Success<Void> _ -> ResponseEntity.ok().build();
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }
}
