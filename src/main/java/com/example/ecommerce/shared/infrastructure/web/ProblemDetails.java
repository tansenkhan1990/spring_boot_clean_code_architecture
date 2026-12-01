package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.shared.domain.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds RFC 9457 problem responses. The {@code type} URI is derived from the error code so it is
 * stable across releases, and {@code detail} only ever carries text the domain already considered
 * safe for clients — never a stack trace or an internal class name.
 */
public final class ProblemDetails {

    private static final String TYPE_BASE = "https://errors.example.com/";

    private ProblemDetails() {
    }

    public static ProblemDetail of(ErrorCode code, String detail, String instance) {
        HttpStatus status = ErrorCodeStatus.of(code);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, safeDetail(code, detail));
        problem.setType(URI.create(TYPE_BASE + code.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-')));
        problem.setTitle(title(code));
        problem.setInstance(URI.create(instance == null ? "/" : instance));
        problem.setProperty("code", code.name());
        return problem;
    }

    public static ProblemDetail of(UseCaseResult.Failure<?> failure, String instance) {
        ProblemDetail problem = of(failure.code(), failure.detail(), instance);
        if (!failure.errors().isEmpty()) {
            problem.setProperty("errors", fieldErrors(failure.errors()));
        }
        return problem;
    }

    public static ProblemDetail validation(String detail, Map<String, String> errors, String instance) {
        ProblemDetail problem = of(ErrorCode.VALIDATION_FAILED, detail, instance);
        problem.setProperty("errors", fieldErrors(errors));
        return problem;
    }

    private static java.util.List<Map<String, String>> fieldErrors(Map<String, String> errors) {
        java.util.List<Map<String, String>> list = new java.util.ArrayList<>();
        errors.forEach((field, message) -> {
            Map<String, String> entry = new LinkedHashMap<>();
            entry.put("field", field);
            entry.put("message", message);
            list.add(entry);
        });
        return list;
    }

    private static String title(ErrorCode code) {
        String[] words = code.name().toLowerCase(java.util.Locale.ROOT).split("_");
        StringBuilder title = new StringBuilder();
        for (String word : words) {
            if (!title.isEmpty()) {
                title.append(' ');
            }
            title.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return title.toString();
    }

    /** Strips the {@code CODE: } prefix that {@code BusinessRuleViolation} adds to its message. */
    private static String safeDetail(ErrorCode code, String detail) {
        if (detail == null || detail.isBlank()) {
            return title(code);
        }
        String prefix = code.name() + ": ";
        return detail.startsWith(prefix) ? detail.substring(prefix.length()) : detail;
    }
}
