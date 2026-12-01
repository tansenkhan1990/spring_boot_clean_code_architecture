package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.domain.Money;

import java.math.BigDecimal;

/**
 * Money as it appears on the wire: the amount is a string so no client can lose precision by
 * parsing it as a float.
 */
public record MoneyDto(String amount, String currency) {

    public static MoneyDto from(Money money) {
        return money == null ? null : new MoneyDto(money.amount().toPlainString(), money.currency().name());
    }

    public static MoneyDto of(BigDecimal amount, String currency) {
        return new MoneyDto(amount.toPlainString(), currency);
    }
}
