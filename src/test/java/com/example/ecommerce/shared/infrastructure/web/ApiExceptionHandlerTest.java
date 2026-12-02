package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.domain.InvariantViolation;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void invariantViolationIsInternalServerErrorWithoutLeakingDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/checkout");

        var response = handler.handleInvariant(
                new InvariantViolation("secret internal state"),
                request);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().getProperties())
                .containsEntry("code", "INTERNAL_ERROR");
        assertThat(response.getBody().getDetail())
                .isEqualTo("the request could not be completed");
    }
}
