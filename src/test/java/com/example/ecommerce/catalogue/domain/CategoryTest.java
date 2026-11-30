package com.example.ecommerce.catalogue.domain;

import com.example.ecommerce.shared.domain.BusinessRuleViolation;
import com.example.ecommerce.shared.domain.ErrorCode;
import com.example.ecommerce.shared.domain.id.CategoryId;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CategoryTest {

    @Test
    void rejectsNullNameAsBusinessRuleViolation() {
        assertThatThrownBy(() -> Category.create(
                new CategoryId(UUID.randomUUID()), null, null, Instant.parse("2026-01-01T00:00:00Z")))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting("code")
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void trimsAndCreatesActiveCategory() {
        Category category = Category.create(
                new CategoryId(UUID.randomUUID()), "  Electronics  ", null,
                Instant.parse("2026-01-01T00:00:00Z"));

        assertThat(category.name()).isEqualTo("Electronics");
        assertThat(category.status()).isEqualTo(CategoryStatus.ACTIVE);
    }
}
