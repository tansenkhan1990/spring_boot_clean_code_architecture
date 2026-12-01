package com.example.ecommerce.checkout.application;

import com.example.ecommerce.cart.api.CartLine;
import com.example.ecommerce.cart.api.CartSnapshot;
import com.example.ecommerce.catalogue.api.ProductCatalogue;
import com.example.ecommerce.catalogue.api.ProductSnapshot;
import com.example.ecommerce.inventory.api.ReservationLine;
import com.example.ecommerce.order.api.OrderDraftLine;
import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.Money;

import java.util.ArrayList;
import java.util.List;

/**
 * Re-prices every cart line from the catalogue inside the checkout transaction. A price or
 * availability change aborts the checkout instead of silently charging a different amount.
 */
final class CheckoutPricingPolicy {

    private final ProductCatalogue catalogue;

    CheckoutPricingPolicy(ProductCatalogue catalogue) {
        this.catalogue = catalogue;
    }

    PricedCart price(CartSnapshot cart) {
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
        return new PricedCart(draftLines, reservationLines, total);
    }

    record PricedCart(List<OrderDraftLine> draftLines, List<ReservationLine> reservationLines, Money total) {
    }
}
