package com.example.ecommerce.cart.api;

import com.example.ecommerce.shared.domain.Currency;
import com.example.ecommerce.shared.domain.Money;

import java.util.List;
import java.util.UUID;

/** Published cart view. Totals are computed from the lines, never stored as mutable state. */
public record CartSnapshot(
        UUID cartId,
        long version,
        String status,
        Currency currency,
        List<CartLine> lines,
        int itemCount,
        Money subtotal) {

    public CartSnapshot {
        lines = List.copyOf(lines);
    }
}
