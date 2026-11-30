package com.example.ecommerce.shared.application.port;

import java.util.function.Supplier;

/**
 * The only transaction primitive the application knows. Implemented with Spring's
 * TransactionTemplate in infrastructure, so transaction boundaries are visible in use cases and
 * no framework annotation leaks into application code.
 */
public interface UnitOfWork {

    <T> T inTransaction(Supplier<T> work);

    <T> T inReadOnlyTransaction(Supplier<T> work);

    default void runInTransaction(Runnable work) {
        inTransaction(() -> {
            work.run();
            return null;
        });
    }
}
