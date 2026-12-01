package com.example.ecommerce.shared.infrastructure.web;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A validated pagination window. Every paged endpoint accepts the same bounds, so the rule lives
 * in one place instead of being restated (and drifting) in each controller.
 */
public record PageParameters(int page, int size) {

    public static final int MAX_SIZE = 100;

    public PageParameters {
        Map<String, String> errors = new LinkedHashMap<>();
        if (page < 0) {
            errors.put("page", "must be >= 0");
        }
        if (size < 1 || size > MAX_SIZE) {
            errors.put("size", "must be between 1 and " + MAX_SIZE);
        }
        if (!errors.isEmpty()) {
            throw new BadRequestException("invalid pagination", errors);
        }
    }

    public static PageParameters of(int page, int size) {
        return new PageParameters(page, size);
    }
}
