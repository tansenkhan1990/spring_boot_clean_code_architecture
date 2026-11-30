package com.example.ecommerce.payment.infrastructure.gateway;

import com.example.ecommerce.payment.application.port.PaymentGateway;
import com.example.ecommerce.shared.domain.Money;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Deterministic in-process payment provider used when no real PSP is configured.
 *
 * <p>Outcomes are derived from the amount's minor units so every failure path is reproducible in
 * tests and demos: amounts ending in the configured decline suffix are declined, amounts ending in
 * the ambiguous suffix simulate a provider timeout, and everything else is approved. Approved
 * references are derived from the payment id, which makes them stable across restarts and
 * reconciliation idempotent without keeping any per-payment state in memory.</p>
 */
public final class SimulatedPaymentGateway implements PaymentGateway {

    private final String declineSuffix;
    private final String ambiguousSuffix;

    public SimulatedPaymentGateway(String declineSuffix, String ambiguousSuffix) {
        this.declineSuffix = declineSuffix;
        this.ambiguousSuffix = ambiguousSuffix;
    }

    @Override
    public AuthorizationResult authorize(AuthorizationRequest request) {
        String minorUnits = minorUnits(request.amount());
        if (minorUnits.endsWith(ambiguousSuffix)) {
            // A real provider assigns a reference before the response is lost, so the reference is
            // returned here too: reconciliation needs it to ask about the payment.
            return new AuthorizationResult.Ambiguous("simulated provider timeout", referenceFor(request.paymentId()));
        }
        if (minorUnits.endsWith(declineSuffix)) {
            return new AuthorizationResult.Declined("SIMULATED_DECLINE");
        }
        return new AuthorizationResult.Approved(referenceFor(request.paymentId()));
    }

    @Override
    public ProviderStatus fetchStatus(String providerReference) {
        if (providerReference == null || providerReference.isBlank()) {
            return new ProviderStatus.NotFound();
        }
        if (providerReference.startsWith("sim_")) {
            return new ProviderStatus.Approved(providerReference);
        }
        return new ProviderStatus.Unknown("unrecognised provider reference");
    }

    /** Stable, collision-free reference derived from the payment id; no in-memory state required. */
    private String referenceFor(UUID paymentId) {
        return "sim_" + Long.toUnsignedString(paymentId.getMostSignificantBits(), 36)
                + "_" + paymentId.toString().substring(0, 8);
    }

    private String minorUnits(Money amount) {
        BigDecimal scaled = amount.amount().movePointRight(amount.currency().scale());
        return scaled.toBigInteger().abs().toString();
    }
}
