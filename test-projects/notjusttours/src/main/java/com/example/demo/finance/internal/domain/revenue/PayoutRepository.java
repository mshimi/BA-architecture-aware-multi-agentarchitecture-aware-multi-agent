package com.example.demo.finance.internal.domain.revenue;

import java.util.Optional;

/**
 * The domain's door to stored payouts — a port, declared here and implemented by {@code infrastructure}. The
 * domain states what it needs and never learns how it is provided.
 */
public interface PayoutRepository {

    /** Store {@code payout} — the signature {@code CrudRepository} already has, so Spring Data binds it. */
    Payout save(Payout payout);

    /** The payout recorded under this external transfer id — the accountant's double-entry guard. */
    Optional<Payout> findByTransactionId(String transactionId);
}
