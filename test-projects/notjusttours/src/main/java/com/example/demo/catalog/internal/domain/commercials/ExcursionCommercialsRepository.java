package com.example.demo.catalog.internal.domain.commercials;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository port for the {@link ExcursionCommercials} aggregate. Because that aggregate is <em>non-persistent</em>
 * — assembled on demand from the excursion plus the standalone price rules / schedules / stop-sales / offers /
 * config and the resolved markup — this port is really a load-and-assemble (and write-back) facade over those
 * parts, not a mapping to a single table. Looked up by excursion id or by (canonical) slug, the same two ways the
 * excursion itself is. Implemented by an infrastructure adapter.
 */
public interface ExcursionCommercialsRepository {

    /** Persist the aggregate by writing back each of its constituent entities; returns the saved aggregate. */
    ExcursionCommercials save(ExcursionCommercials commercials);

    /** Assemble the commercials aggregate for the excursion with the given id, or empty if no such excursion. */
    Optional<ExcursionCommercials> findById(UUID excursionId);

    /**
     * Assemble a <strong>fresh, uncached</strong> commercials aggregate for the given excursion id — the load
     * used by the write path. Unlike {@link #findById}, a caching implementation must NOT return a shared cached
     * instance here: management commands mutate the aggregate, so each edit needs its own instance to avoid
     * corrupting a concurrently-read cached one. Empty if no such excursion.
     */
    Optional<ExcursionCommercials> findByIdForEdit(UUID excursionId);

    /** Assemble the commercials aggregate for the excursion with the given (canonical) slug, or empty if none. */
    Optional<ExcursionCommercials> findBySlug(String slug);
}
