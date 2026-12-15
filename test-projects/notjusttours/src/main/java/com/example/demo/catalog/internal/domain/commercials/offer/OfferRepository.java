package com.example.demo.catalog.internal.domain.commercials.offer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository port for {@link Offer} — a standalone entity persisted on its own (the non-persistent
 * {@code ExcursionCommercials} aggregate is assembled from its offers on demand). A withdrawn offer is kept
 * (disabled), not deleted. Implemented by an infrastructure adapter.
 */
public interface OfferRepository {

    Offer save(Offer offer);

    Optional<Offer> findById(UUID id);

    /** All offers for an excursion — live and withdrawn — for the commercials aggregate / offers tab. */
    List<Offer> findByExcursionId(UUID excursionId);
}
