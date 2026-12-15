package com.example.demo.finance.internal.domain.cost;

import java.util.Optional;

/**
 * The domain's door to stored supplier payments — a port, declared here and implemented by
 * {@code infrastructure}.
 */
public interface SupplierPaymentRepository {

    /** Store {@code payment} — the signature {@code CrudRepository} already has, so Spring Data binds it. */
    SupplierPayment save(SupplierPayment payment);

    /** The payment recorded under this external transfer id — the accountant's double-entry guard. */
    Optional<SupplierPayment> findByTransactionId(String transactionId);
}
