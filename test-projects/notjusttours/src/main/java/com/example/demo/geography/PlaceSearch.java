package com.example.demo.geography;

import java.util.Set;

/**
 * Criteria for the merged hotels-and-cities place search ({@link GeographyQueries#searchPlaces}). {@link #scope}
 * picks which of the two tables to include; {@link #locationTypes} narrows the location side ({@code null} / empty =
 * all types) and is ignored when the scope excludes locations; {@link #query} is a case-insensitive name / slug
 * contains-match applied to both. Only active places are returned.
 */
public record PlaceSearch(Scope scope, Set<LocationType> locationTypes, String query) {

    /** Which of the two merged tables to include. */
    public enum Scope {
        /** Locations only (of the given {@link PlaceSearch#locationTypes()}). */
        HOTELS_ONLY,
        /** Cities only. */
        CITIES_ONLY,
        /** Both, merged. */
        BOTH
    }
}
