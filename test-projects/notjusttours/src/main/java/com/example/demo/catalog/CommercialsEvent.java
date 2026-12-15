package com.example.demo.catalog;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events for an excursion's commercials (its price rules, schedules, stop-sales, offers and config). Part
 * of the {@code catalog} module's public API (module root, not {@code internal}) so listeners may react via
 * {@code @ApplicationModuleListener} / {@code @EventListener}.
 *
 * <p>A single {@link Changed} event covers every commercials write. Its consumer today is the storefront's
 * commercials cache ({@code CachingExcursionCommercialsRepository}), which drops the affected excursion's
 * assembled aggregate on it — so a write that bypasses that cache's own {@code save} (a direct sub-table write,
 * a future module) still invalidates immediately instead of waiting out the TTL.
 *
 * <p>It carries only the excursion id (plus a timestamp): consumers re-derive from authoritative state rather
 * than diff the change, which keeps the contract trivial and the payload tiny (an id fits the Modulith
 * {@code event_publication} serialized-event column). Sealed: the commercials write-event set is closed.
 */
public sealed interface CommercialsEvent {

    /** The excursion whose commercials changed. */
    UUID excursionId();

    /** When the event occurred. */
    Instant occurredAt();

    /**
     * An excursion's commercials changed — a price rule, schedule, stop-sale, offer or its config was written.
     * The id is enough to target an eviction / re-read; consumers re-assemble from current state.
     */
    record Changed(UUID excursionId, Instant occurredAt) implements CommercialsEvent {
        public Changed(UUID excursionId) {
            this(excursionId, Instant.now());
        }
    }
}