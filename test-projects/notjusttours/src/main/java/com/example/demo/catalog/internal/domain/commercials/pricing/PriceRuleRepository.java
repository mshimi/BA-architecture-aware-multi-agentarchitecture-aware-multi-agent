package com.example.demo.catalog.internal.domain.commercials.pricing;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository port for {@link PriceRule} — a standalone entity persisted on its own (the non-persistent
 * {@code ExcursionCommercials} aggregate is assembled from its rules on demand). Implemented by an
 * infrastructure adapter.
 */
public interface PriceRuleRepository {

    PriceRule save(PriceRule rule);

    Optional<PriceRule> findById(UUID id);

    /** All rules for an excursion — active and retired — for the commercials aggregate / pricing tab. */
    List<PriceRule> findByExcursionId(UUID excursionId);
}
