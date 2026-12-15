package com.example.demo.cart.internal.order.application;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * A {@link PlatformTransactionManager} that manages nothing — for unit tests of classes that wrap their
 * database work in {@code TransactionTemplate} blocks (A13). The template's callback runs; no transaction,
 * no connection, no rollback semantics. Anything that needs the real thing is an integration test.
 */
final class NoOpTransactions {

    private NoOpTransactions() {
    }

    static PlatformTransactionManager manager() {
        return new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }

            @Override
            public void commit(TransactionStatus status) {
            }

            @Override
            public void rollback(TransactionStatus status) {
            }
        };
    }
}
