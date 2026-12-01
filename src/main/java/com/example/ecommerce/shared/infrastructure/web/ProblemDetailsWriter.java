package com.example.ecommerce.shared.infrastructure.web;

import com.example.ecommerce.shared.domain.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes an RFC 9457 problem response from outside Spring MVC, where no message converter runs.
 *
 * <p>Spring Security answers rejected requests in the filter chain, before a controller exists.
 * Rendering through {@link ProblemDetails} keeps those 401/403 responses identical in shape to
 * every error produced by {@link ApiExceptionHandler}, and serialising through Jackson keeps the
 * body always well-formed (no hand-built JSON that breaks on a quote or a backslash).</p>
 */
public final class ProblemDetailsWriter {

    private final ObjectMapper objectMapper;

    public ProblemDetailsWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, ErrorCode code, String detail, String instance)
            throws IOException {
        ProblemDetail problem = ProblemDetails.of(code, detail, instance);
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), asBody(problem));
    }

    private static Map<String, Object> asBody(ProblemDetail problem) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", String.valueOf(problem.getType()));
        body.put("title", problem.getTitle());
        body.put("status", problem.getStatus());
        body.put("detail", problem.getDetail());
        body.put("instance", String.valueOf(problem.getInstance()));
        if (problem.getProperties() != null) {
            body.putAll(problem.getProperties());
        }
        return body;
    }
}
