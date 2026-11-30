package com.example.ecommerce.web.controller;

import com.example.ecommerce.identity.application.dto.IssuedTokens;
import com.example.ecommerce.identity.application.dto.RegisteredAccount;
import com.example.ecommerce.identity.application.usecase.AuthenticateCustomer;
import com.example.ecommerce.identity.application.usecase.Logout;
import com.example.ecommerce.identity.application.usecase.RefreshAccessToken;
import com.example.ecommerce.identity.application.usecase.RegisterCustomer;
import com.example.ecommerce.shared.application.UseCaseResult;
import com.example.ecommerce.web.dto.TokenResponse;
import com.example.ecommerce.web.error.ApiExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Map;

/**
 * Authentication endpoints. The controller only validates shape, delegates to a use case and maps
 * the result; every business rule (lockout, rate limit, reuse detection) lives in the use case.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegisterCustomer registerCustomer;
    private final AuthenticateCustomer authenticateCustomer;
    private final RefreshAccessToken refreshAccessToken;
    private final Logout logout;

    public AuthController(RegisterCustomer registerCustomer, AuthenticateCustomer authenticateCustomer,
                          RefreshAccessToken refreshAccessToken, Logout logout) {
        this.registerCustomer = registerCustomer;
        this.authenticateCustomer = authenticateCustomer;
        this.refreshAccessToken = refreshAccessToken;
        this.logout = logout;
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 12, max = 128) String password,
            @NotBlank @Size(min = 1, max = 100) String displayName) {
    }

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }

    public record LogoutRequest(String refreshToken) {
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request,
                                      HttpServletRequest servletRequest) {
        return switch (registerCustomer.execute(request.email(), request.password(), request.displayName())) {
            case UseCaseResult.Success<RegisteredAccount> success -> ResponseEntity
                    .created(URI.create("/api/v1/customers/me"))
                    .body(Map.of("accountId", success.value().accountId().toString(),
                            "customerId", success.value().customerId().toString(),
                            "email", success.value().email()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String clientKey = clientKey(servletRequest);
        return switch (authenticateCustomer.execute(request.email(), request.password(), clientKey)) {
            case UseCaseResult.Success<IssuedTokens> success ->
                    ResponseEntity.ok(TokenResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@Valid @RequestBody RefreshRequest request,
                                     HttpServletRequest servletRequest) {
        return switch (refreshAccessToken.execute(request.refreshToken())) {
            case UseCaseResult.Success<IssuedTokens> success ->
                    ResponseEntity.ok(TokenResponse.from(success.value()));
            case UseCaseResult.Failure<?> failure ->
                    ApiExceptionHandler.fromFailure(failure, servletRequest.getRequestURI());
        };
    }

    @PostMapping("/logout")
    public ResponseEntity<ProblemDetail> logout(@RequestBody(required = false) LogoutRequest request) {
        logout.execute(request == null ? null : request.refreshToken());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    /** Rate limiting is keyed on the client address; a proxy must set the forwarded header. */
    private String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
