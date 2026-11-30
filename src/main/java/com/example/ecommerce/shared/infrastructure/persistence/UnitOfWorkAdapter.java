package com.example.ecommerce.shared.infrastructure.persistence;

import com.example.ecommerce.shared.application.port.UnitOfWork;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/**
 * The single implementation of the application's transaction contract. Propagation is REQUIRED,
 * so a use case that calls another use case inside its transaction joins that transaction instead
 * of starting a second one.
 */
public final class UnitOfWorkAdapter implements UnitOfWork {

    private final TransactionTemplate writeTemplate;
    private final TransactionTemplate readOnlyTemplate;

    public UnitOfWorkAdapter(PlatformTransactionManager transactionManager) {
        this.writeTemplate = new TransactionTemplate(transactionManager);
        this.writeTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

        this.readOnlyTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
        this.readOnlyTemplate.setReadOnly(true);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return writeTemplate.execute(status -> work.get());
    }

    @Override
    public <T> T inReadOnlyTransaction(Supplier<T> work) {
        return readOnlyTemplate.execute(status -> work.get());
    }
}
