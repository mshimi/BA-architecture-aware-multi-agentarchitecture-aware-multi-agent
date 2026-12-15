package com.example.demo.geography.internal.queries;

/**
 * Cache names for the geography read side — per aggregate, the full ordered {@code Detail} list plus an
 * {@code id → Detail} index derived from it (Q5: by-id lookups — the booking-flow hot path resolving pickup
 * hotels — used to scan the list linearly). Populated by {@link GeographyDetailCache}, invalidated (with a
 * hierarchy cascade, list and index together) by {@link GeographyCacheEvictionListener}.
 */
final class GeographyCaches {

    static final String COUNTRIES = "geography.countries";
    static final String CITIES = "geography.cities";
    static final String AREAS = "geography.areas";
    static final String LOCATIONS = "geography.locations";
    static final String SITES = "geography.sites";

    /** The Google-autocomplete restriction rectangle over all drawn city polygons (GEO REFACTOR). */
    static final String PLACES_BOUNDS = "geography.placesBounds";

    static final String COUNTRIES_BY_ID = "geography.countries.byId";
    static final String CITIES_BY_ID = "geography.cities.byId";
    static final String AREAS_BY_ID = "geography.areas.byId";
    static final String LOCATIONS_BY_ID = "geography.locations.byId";
    static final String SITES_BY_ID = "geography.sites.byId";

    private GeographyCaches() {
    }
}
