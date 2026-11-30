package com.example.ecommerce.shared.domain;

/**
 * ISO-4217 subset used by the platform. The scale is the number of minor units used for
 * rounding and storage; monetary arithmetic always rounds half-even at this scale.
 */
public enum Currency {
    EUR(2),
    USD(2),
    GBP(2);

    private final int scale;

    Currency(int scale) {
        this.scale = scale;
    }

    public int scale() {
        return scale;
    }

    public static Currency parse(String code) {
        if (code == null) {
            throw new IllegalArgumentException("currency.required");
        }
        try {
            return Currency.valueOf(code.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("currency.unsupported:" + code);
        }
    }
}
