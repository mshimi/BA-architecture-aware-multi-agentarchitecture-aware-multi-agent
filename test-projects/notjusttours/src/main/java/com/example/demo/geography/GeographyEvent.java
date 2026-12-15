package com.example.demo.geography;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code geography} aggregates. One event per aggregate — fired on
 * <em>every</em> mutation (create / rename / activation change / image / type change) of that aggregate, so
 * consumers (a future search index, a read-side cache, audit) only track a single signal per kind.
 *
 * <p>Sealed so consumers can exhaustively {@code switch}. Published automatically when the aggregate is
 * saved (each extends {@code AbstractAggregateRoot} and {@code registerEvent}s these).
 */
public sealed interface GeographyEvent {

    /** When the change occurred. */
    Instant occurredAt();

    /** A country was created or changed. */
    record CountryStateChanged(UUID countryId, Instant occurredAt) implements GeographyEvent {
        public CountryStateChanged(UUID countryId) {
            this(countryId, Instant.now());
        }
    }

    /** A city was created or changed. */
    record CityStateChanged(UUID cityId, Instant occurredAt) implements GeographyEvent {
        public CityStateChanged(UUID cityId) {
            this(cityId, Instant.now());
        }
    }

    /** An area was created or changed. */
    record AreaStateChanged(UUID areaId, Instant occurredAt) implements GeographyEvent {
        public AreaStateChanged(UUID areaId) {
            this(areaId, Instant.now());
        }
    }

    /** A location was created or changed. */
    record LocationStateChanged(UUID locationId, Instant occurredAt) implements GeographyEvent {
        public LocationStateChanged(UUID locationId) {
            this(locationId, Instant.now());
        }
    }

    /** A site was created or changed. */
    record SiteStateChanged(UUID siteId, Instant occurredAt) implements GeographyEvent {
        public SiteStateChanged(UUID siteId) {
            this(siteId, Instant.now());
        }
    }
}
