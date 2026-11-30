package com.example.ecommerce.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Immutable monetary value. Amounts are always normalised to the currency scale, and arithmetic
 * across currencies is rejected rather than silently converted (there is no FX policy here).
 */
public record Money(BigDecimal amount, Currency currency) implements Comparable<Money> {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (amount.stripTrailingZeros().scale() > currency.scale()) {
            amount = amount.setScale(currency.scale(), RoundingMode.HALF_EVEN);
        } else {
            amount = amount.setScale(currency.scale(), RoundingMode.UNNECESSARY);
        }
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("money.negative");
        }
    }

    public static Money of(String amount, Currency currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    public static Money of(BigDecimal amount, Currency currency) {
        return new Money(amount, currency);
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    /** Subtracts, rejecting a negative result: use only where the domain guarantees non-negativity. */
    public Money minus(Money other) {
        requireSameCurrency(other);
        if (amount.compareTo(other.amount) < 0) {
            throw new BusinessRuleViolation(ErrorCode.INVALID_PRICE, "money.result.negative");
        }
        return new Money(amount.subtract(other.amount), currency);
    }

    public Money times(int quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("money.quantity.negative");
        }
        return new Money(amount.multiply(BigDecimal.valueOf(quantity)), currency);
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) > 0;
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount);
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + currency.name();
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (currency != other.currency) {
            throw new BusinessRuleViolation(ErrorCode.CURRENCY_MISMATCH,
                    "currencies differ: %s vs %s".formatted(currency, other.currency));
        }
    }
}
