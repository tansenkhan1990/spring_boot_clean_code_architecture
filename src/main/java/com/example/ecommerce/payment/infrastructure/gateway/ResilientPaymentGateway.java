package com.example.ecommerce.payment.infrastructure.gateway;

import com.example.ecommerce.payment.application.port.PaymentGateway;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Applies the resilience policy the architecture requires around any payment provider: a hard
 * timeout on the call and a circuit breaker that stops hammering a provider that is failing.
 *
 * <p>This is a decorator, so the policy is testable and the provider implementation stays free of
 * resilience concerns. A timeout or an open circuit is reported as {@code Ambiguous}, never as a
 * decline: the charge may or may not have happened, and only reconciliation may decide.</p>
 */
public final class ResilientPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(ResilientPaymentGateway.class);

    private final PaymentGateway delegate;
    private final TimeLimiter timeLimiter;
    private final CircuitBreaker circuitBreaker;
    private final ExecutorService executor;

    public ResilientPaymentGateway(PaymentGateway delegate, Duration timeout) {
        this.delegate = delegate;
        this.timeLimiter = TimeLimiter.of(TimeLimiterConfig.custom()
                .timeoutDuration(timeout)
                .cancelRunningFuture(true)
                .build());
        this.circuitBreaker = CircuitBreaker.of("payment-provider", CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50f)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build());
        this.executor = Executors.newVirtualThreadPerTaskExecutor();
    }

    @Override
    public AuthorizationResult authorize(AuthorizationRequest request) {
        if (!circuitBreaker.tryAcquirePermission()) {
            log.warn("payment.provider.circuit_open paymentId={}", request.paymentId());
            return new AuthorizationResult.Ambiguous("payment provider circuit is open");
        }
        long startedAt = System.nanoTime();
        try {
            AuthorizationResult result = timeLimiter.executeFutureSupplier(
                    () -> executor.submit(() -> delegate.authorize(request)));
            circuitBreaker.onSuccess(System.nanoTime() - startedAt, TimeUnit.NANOSECONDS);
            return result;
        } catch (TimeoutException e) {
            circuitBreaker.onError(System.nanoTime() - startedAt, TimeUnit.NANOSECONDS, e);
            return new AuthorizationResult.Ambiguous("payment provider timed out");
        } catch (ExecutionException e) {
            circuitBreaker.onError(System.nanoTime() - startedAt, TimeUnit.NANOSECONDS, e.getCause());
            return new AuthorizationResult.ProviderError("payment provider call failed");
        } catch (Exception e) {
            circuitBreaker.onError(System.nanoTime() - startedAt, TimeUnit.NANOSECONDS, e);
            return new AuthorizationResult.ProviderError("payment provider call failed");
        }
    }

    @Override
    public ProviderStatus fetchStatus(String providerReference) {
        // Reconciliation is a background read: it must not be blocked by the breaker that protects
        // the money-moving path, and a failure there is already handled as UNKNOWN by the caller.
        try {
            return timeLimiter.executeFutureSupplier(
                    () -> executor.submit(() -> delegate.fetchStatus(providerReference)));
        } catch (Exception e) {
            return new ProviderStatus.Unknown("provider status lookup failed");
        }
    }

    /** Visible for tests and for a graceful shutdown hook. */
    public CircuitBreaker circuitBreaker() {
        return circuitBreaker;
    }

    public void close() {
        executor.shutdownNow();
    }

    /** Convenience for wiring: the simulator is the only provider today. */
    public static ResilientPaymentGateway around(PaymentGateway delegate, Duration timeout) {
        return new ResilientPaymentGateway(delegate, timeout);
    }
}
