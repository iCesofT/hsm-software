package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.application.port.UnitOfWork;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

@Component
class TransactionalUnitOfWork implements UnitOfWork {

    private final TransactionTemplate required;
    private final TransactionTemplate requiresNew;

    TransactionalUnitOfWork(PlatformTransactionManager transactionManager) {
        this.required = new TransactionTemplate(transactionManager);
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return required.execute(status -> work.get());
    }

    @Override
    public <T> T inNewTransaction(Supplier<T> work) {
        return requiresNew.execute(status -> work.get());
    }
}
