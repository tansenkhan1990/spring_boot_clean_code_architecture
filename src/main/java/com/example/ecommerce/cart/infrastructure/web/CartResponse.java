package com.example.ecommerce.cart.infrastructure.web;

import com.example.ecommerce.shared.infrastructure.web.MoneyDto;
import com.example.ecommerce.cart.api.CartLine;
import com.example.ecommerce.cart.api.CartSnapshot;

import java.util.List;
import java.util.UUID;

public record CartResponse(
        UUID cartId,
        String status,
        String currency,
        List<Item> items,
        Totals totals,
        long version) {

    public record Item(UUID itemId, UUID productId, String name, MoneyDto unitPrice, int quantity,
                       MoneyDto lineTotal) {
    }

    public record Totals(int itemCount, MoneyDto subtotal) {
    }

    public static CartResponse from(CartSnapshot cart) {
        List<Item> items = cart.lines().stream().map(CartResponse::toItem).toList();
        return new CartResponse(cart.cartId(), cart.status(),
                cart.currency() == null ? null : cart.currency().name(), items,
                new Totals(cart.itemCount(), MoneyDto.from(cart.subtotal())), cart.version());
    }

    private static Item toItem(CartLine line) {
        return new Item(line.itemId(), line.productId().value(), line.productName(),
                MoneyDto.from(line.unitPrice()), line.quantity(), MoneyDto.from(line.lineTotal()));
    }
}
