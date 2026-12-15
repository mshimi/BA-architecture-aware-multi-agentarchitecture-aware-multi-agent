package com.example.demo.catalog.internal.domain.commercials.stopsale;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository port for {@link StopSale}. Unlike price rules / schedules, a stop-sale has no lifecycle — removing
 * it re-opens the departures it shut, so it is {@link #deleteById(UUID) deleted} rather than deactivated.
 * Implemented by an infrastructure adapter.
 */
public interface StopSaleRepository {

    StopSale save(StopSale stopSale);

    Optional<StopSale> findById(UUID id);

    /** All stop-sales for an excursion, for the commercials aggregate / stop-sales list. */
    List<StopSale> findByExcursionId(UUID excursionId);

    void deleteById(UUID id);
}
