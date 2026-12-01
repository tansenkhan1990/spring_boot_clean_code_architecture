package com.example.ecommerce.checkout.infrastructure.web;

import com.example.ecommerce.checkout.application.HandlePaymentWebhook;
import com.example.ecommerce.checkout.application.ReconcilePayments;
import com.example.ecommerce.payment.api.PaymentOperations;
import com.example.ecommerce.payment.api.PaymentView;
import com.example.ecommerce.payment.api.PaymentWebhookVerifier;
import com.example.ecommerce.shared.infrastructure.web.ApiResponses;
import com.example.ecommerce.shared.infrastructure.web.AuthenticatedCustomer;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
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

    private final PaymentOperations payments;
    private final ReconcilePayments reconcilePayments;
    private final HandlePaymentWebhook handlePaymentWebhook;

    public PaymentController(PaymentOperations payments, ReconcilePayments reconcilePayments,
                             HandlePaymentWebhook handlePaymentWebhook) {
        this.payments = payments;
        this.reconcilePayments = reconcilePayments;
        this.handlePaymentWebhook = handlePaymentWebhook;
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse get(@PathVariable UUID paymentId, Authentication authentication) {
        return PaymentResponse.from(payments.requireForCustomer(paymentId,
                AuthenticatedCustomer.customerId(authentication),
                AuthenticatedCustomer.isAdmin(authentication)));
    }

    /**
     * Manual confirmation for simulator flows: asks the provider for the authoritative status and
     * applies it across the payment, order, stock and cart. It never assumes success.
     */
    @PostMapping("/{paymentId}/confirm")
    public ResponseEntity<?> confirm(@PathVariable UUID paymentId, Authentication authentication,
                                     HttpServletRequest servletRequest) {
        return ApiResponses.respondWith(
                reconcilePayments.executeFor(paymentId, AuthenticatedCustomer.customerId(authentication),
                        AuthenticatedCustomer.isAdmin(authentication)),
                PaymentController::statusOf, PaymentResponse::from, servletRequest);
    }

    /** A payment the provider has not settled is accepted, not confirmed; anything else is final. */
    private static HttpStatus statusOf(PaymentView payment) {
        boolean awaitingProvider = "PENDING".equals(payment.status())
                || "REQUIRES_RECONCILIATION".equals(payment.status());
        return awaitingProvider ? HttpStatus.ACCEPTED : HttpStatus.OK;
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
        return ApiResponses.noBody(handlePaymentWebhook.execute(provider, rawBody, signature, headers),
                HttpStatus.OK, servletRequest);
    }
}
