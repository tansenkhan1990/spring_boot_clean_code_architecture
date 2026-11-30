package com.example.ecommerce.checkout.application;

import com.example.ecommerce.cart.api.CartLine;
import com.example.ecommerce.cart.api.CartOperations;
import com.example.ecommerce.cart.api.CartSnapshot;
import com.example.ecommerce.catalogue.api.ProductCatalogue;
import com.example.ecommerce.catalogue.api.ProductSnapshot;
import com.example.ecommerce.checkout.api.CheckoutResponse;
import com.example.ecommerce.customer.api.CustomerDirectory;
import com.example.ecommerce.inventory.api.ReservationLine;
import com.example.ecommerce.inventory.api.StockService;
import com.example.ecommerce.order.api.OrderDraftLine;
import com.example.ecommerce.order.api.OrderLifecycle;
import com.example.ecommerce.payment.api.AuthorizationOutcome;
import com.example.ecommerce.payment.api.PaymentOperations;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.application.port.Clock;
import com.example.ecommerce.shared.application.port.IdGenerator;
import com.example.ecommerce.shared.application.port.IdempotencyStore;
import com.example.ecommerce.shared.application.port.UnitOfWork;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;
import com.example.ecommerce.shared.domain.id.CustomerId;
import com.example.ecommerce.shared.domain.id.PaymentId;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Orchestrates checkout as two database transactions separated by an external provider call:
 * <ol>
 *   <li>transaction 1: validate, re-price, reserve stock, create order and payment, check out the cart;</li>
 *   <li>provider authorization outside any transaction;</li>
 *   <li>transaction 2: apply success, decline (with compensation) or reconciliation.</li>
 * </ol>
 * The idempotency record is completed provisionally inside transaction 1 so a crash can never
 * produce a second order for the same key.
 */
public final class CheckoutUseCase {

    private static final Pattern KEY_SHAPE = Pattern.compile("^[A-Za-z0-9_.:-]{16,128}$");
    private static final String OPERATION = "CHECKOUT";

    private final CustomerDirectory customers;
    private final CartOperations carts;
    private final ProductCatalogue catalogue;
    private final StockService stock;
    private final OrderLifecycle orders;
    private final PaymentOperations payments;
    private final IdempotencyStore idempotency;
    private final UnitOfWork unitOfWork;
    private final Clock clock;
    private final IdGenerator idGenerator;
    private final Duration claimTtl;

    public CheckoutUseCase(CustomerDirectory customers, CartOperations carts, ProductCatalogue catalogue,
                           StockService stock, OrderLifecycle orders, PaymentOperations payments,
                           IdempotencyStore idempotency, UnitOfWork unitOfWork, Clock clock,
                           IdGenerator idGenerator, Duration claimTtl) {
        this.customers = customers;
        this.carts = carts;
        this.catalogue = catalogue;
        this.stock = stock;
        this.orders = orders;
        this.payments = payments;
        this.idempotency = idempotency;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
        this.idGenerator = idGenerator;
        this.claimTtl = claimTtl;
    }

    public UseCaseResult<CheckoutResponse> execute(CustomerId customerId, String idempotencyKey,
                                                   Long expectedCartVersion) {
        if (idempotencyKey == null || !KEY_SHAPE.matcher(idempotencyKey).matches()) {
            return UseCaseResult.fail(ErrorCode.IDEMPOTENCY_KEY_INVALID,
                    "Idempotency-Key must be 16-128 characters of [A-Za-z0-9_.:-]");
        }
        IdempotencyStore.IdempotencyScope scope =
                new IdempotencyStore.IdempotencyScope(customerId.value(), OPERATION, idempotencyKey);
        String fingerprint = fingerprint(customerId, expectedCartVersion);
        Instant now = clock.now();

        IdempotencyStore.ClaimResult claim = idempotency.claim(scope, fingerprint, now, claimTtl);
        switch (claim.kind()) {
            case REPLAY -> {
                IdempotencyStore.IdempotencyRecord existing = claim.existing();
                int status = existing.responseStatus() == 0 ? 200 : existing.responseStatus();
                String body = existing.responseBody() == null ? "{\"status\":\"PENDING\"}" : existing.responseBody();
                return UseCaseResult.ok(new CheckoutResponse(status, body, true));
            }
            case IN_PROGRESS -> {
                return UseCaseResult.fail(ErrorCode.CHECKOUT_IN_PROGRESS,
                        "another checkout with this key is still running");
            }
            case FINGERPRINT_CONFLICT -> {
                return UseCaseResult.fail(ErrorCode.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_REQUEST,
                        "this Idempotency-Key was already used with a different request");
            }
            case NEW, TAKEOVER -> {
                // continue below
            }
        }

        try {
            Prepared prepared = unitOfWork.inTransaction(
                    () -> prepare(customerId, idempotencyKey, expectedCartVersion, scope, fingerprint, now));

            AuthorizationOutcome authorization = payments.authorize(prepared.paymentId().value(), now);

            return unitOfWork.inTransaction(
                    () -> finalize(prepared, authorization, scope, fingerprint, now));
        } catch (BusinessRuleViolation e) {
            idempotency.release(scope, fingerprint);
            return UseCaseResult.fail(e.code(), e.detail());
        }
    }

    private Prepared prepare(CustomerId customerId, String idempotencyKey, Long expectedCartVersion,
                             IdempotencyStore.IdempotencyScope scope, String fingerprint, Instant now) {
        customers.ensureActive(customerId);
        CartSnapshot cart = carts.requireCheckoutable(customerId);
        if (expectedCartVersion != null && expectedCartVersion != cart.version()) {
            throw new BusinessRuleViolation(ErrorCode.CART_CHANGED,
                    "cart changed since it was loaded; refresh the cart and retry");
        }

        boolean priceChanged = false;
        List<OrderDraftLine> draftLines = new ArrayList<>();
        List<ReservationLine> reservationLines = new ArrayList<>();
        Money total = Money.zero(cart.currency());

        for (CartLine line : cart.lines()) {
            ProductSnapshot product = catalogue.require(line.productId());
            if (!product.purchasable()) {
                throw new BusinessRuleViolation(ErrorCode.PRODUCT_NOT_PURCHASABLE,
                        "product is no longer purchasable: " + line.productId().value());
            }
            if (!product.unitPrice().equals(line.unitPrice())) {
                priceChanged = true;
            }
            draftLines.add(new OrderDraftLine(product.productId(), product.name(), product.unitPrice(),
                    line.quantity()));
            reservationLines.add(new ReservationLine(product.productId(), line.quantity()));
            total = total.plus(product.unitPrice().times(line.quantity()));
        }
        if (priceChanged) {
            throw new BusinessRuleViolation(ErrorCode.PRICE_CHANGED,
                    "prices changed since the cart was updated; review the cart and retry");
        }

        UUID orderId = idGenerator.nextId();
        PaymentId paymentId = new PaymentId(idGenerator.nextId());

        // Reserve first: a shortage aborts the transaction before any order exists.
        stock.reserve(orderId, reservationLines, now);
        orders.createPending(orderId, customerId, paymentId, draftLines, now);
        payments.createPending(paymentId.value(), orderId, customerId, total,
                "checkout:" + idempotencyKey, now);
        carts.markCheckedOut(customerId, orderId);

        String pendingBody = CheckoutBodies.pending(orderId, paymentId.value(), "PENDING_PAYMENT", 2);
        idempotency.complete(scope, fingerprint, 202, pendingBody, orderId, paymentId.value(), now);

        return new Prepared(orderId, customerId, paymentId, total, pendingBody);
    }

    private UseCaseResult<CheckoutResponse> finalize(Prepared prepared, AuthorizationOutcome authorization,
                                                     IdempotencyStore.IdempotencyScope scope, String fingerprint,
                                                     Instant now) {
        UUID orderId = prepared.orderId();
        UUID paymentId = prepared.paymentId().value();
        int status;
        String body;

        switch (authorization.kind()) {
            case APPROVED -> {
                payments.confirmApproved(paymentId, authorization.providerReference(), now);
                orders.markPaid(orderId, now);
                stock.commit(orderId, now);
                status = 201;
                body = CheckoutBodies.paid(orderId, paymentId, prepared.total().amount(),
                        prepared.total().currency().name());
            }
            case DECLINED -> {
                payments.confirmDeclined(paymentId, authorization.failureCode(), now);
                orders.cancel(orderId, "PAYMENT_DECLINED", now);
                stock.release(orderId, now);
                carts.reactivate(prepared.customerId());
                status = 402;
                body = CheckoutBodies.declined(orderId, paymentId, authorization.failureCode());
            }
            default -> {
                payments.markReconciliationRequired(paymentId,
                        authorization.reason() == null ? "PROVIDER_AMBIGUOUS" : authorization.reason(), now);
                status = 202;
                body = CheckoutBodies.pending(orderId, paymentId, "PENDING_PAYMENT", 3);
            }
        }

        idempotency.complete(scope, fingerprint, status, body, orderId, paymentId, now);
        return UseCaseResult.ok(new CheckoutResponse(status, body, false));
    }

    private String fingerprint(CustomerId customerId, Long expectedCartVersion) {
        String canonical = "CHECKOUT|" + customerId.value() + "|" + (expectedCartVersion == null ? "" : expectedCartVersion);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private record Prepared(UUID orderId, CustomerId customerId, PaymentId paymentId, Money total,
                            String pendingBody) {
    }
}
