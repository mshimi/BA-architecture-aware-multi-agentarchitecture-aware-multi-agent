package com.example.demo.geography;

import com.example.demo.shared.domain.i18n.Translated;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;

/**
 * A merged geography "place" for a storefront picker / search — either a {@link Kind#LOCATION location} (a hotel,
 * airport, …) or a {@link Kind#CITY city}, drawn from the two tables into one list
 * ({@link GeographyQueries#searchPlaces}) and enriched with its ancestry (area → city → country) so the picker can
 * label and filter without extra lookups:
 *
 * <ul>
 *   <li>a <strong>location</strong> resolves its own {@link #areaId}, its {@link #cityId} + {@link #cityName}, and
 *       its {@link #countryId} + {@link #countryName}; {@link #locationType} is set;</li>
 *   <li>a <strong>city</strong> carries its own id as {@link #cityId} (its own name is already {@link #name}, so
 *       {@link #cityName} is {@code null}) plus its {@link #countryId} + {@link #countryName}; {@code areaId} and
 *       {@code locationType} are {@code null}.</li>
 * </ul>
 */
public record PlaceView(
        Kind kind,
        UUID id,
        String slug,
        Translated<String> name,
        /** The location's plain-English name ({@code displayName} on the wire) — set on LOCATION rows, {@code null} on CITY rows. */
        @JsonProperty("displayName") String enName,
        LocationType locationType,
        UUID cityId,
        Translated<String> cityName,
        UUID areaId,
        /** The resolved area's plain name — LOCATION rows inside a drawn area only; the picker's context line. */
        String areaName,
        UUID countryId,
        Translated<String> countryName,
        /**
         * GEO REFACTOR: an opaque reference for a place suggested by the lookup but NOT YET in our
         * catalog — {@code id} is null then, and the client redeems the ref via
         * {@code POST /api/public/places/select} to adopt it and receive a real id. Null on every
         * catalog-backed row.
         */
        String ref) {

    /** Which table the place came from. */
    public enum Kind {
        LOCATION,
        CITY
    }
}
