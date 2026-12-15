package com.example.demo.geography;

import java.util.UUID;

/**
 * Sealed hierarchy of {@code geography} domain-rule violations (the typed replacement for bare
 * {@link IllegalStateException}/{@link IllegalArgumentException}). Each variant is a {@code final}
 * {@link RuntimeException} implementing this interface, so it stays throwable while error handlers can
 * exhaustively {@code switch} when mapping failures to responses.
 */
public sealed interface GeographyException {

    final class CountryNotFound extends RuntimeException implements GeographyException {
        public CountryNotFound(UUID id) {
            super("Country not found: " + id);
        }
    }

    final class CityNotFound extends RuntimeException implements GeographyException {
        public CityNotFound(UUID id) {
            super("City not found: " + id);
        }
    }

    final class AreaNotFound extends RuntimeException implements GeographyException {
        public AreaNotFound(UUID id) {
            super("Area not found: " + id);
        }
    }

    final class LocationNotFound extends RuntimeException implements GeographyException {
        public LocationNotFound(UUID id) {
            super("Location not found: " + id);
        }
    }

    /** A slug is already used by another sibling (countries/cities globally; areas per city; locations per area). */
    final class SlugAlreadyExists extends RuntimeException implements GeographyException {
        public SlugAlreadyExists(String slug) {
            super("Slug already in use: " + slug);
        }
    }

    /** A country with this ISO 3166-1 alpha-2 code already exists. */
    final class IsoCodeAlreadyExists extends RuntimeException implements GeographyException {
        public IsoCodeAlreadyExists(String isoCode) {
            super("ISO code already in use: " + isoCode);
        }
    }

    final class SiteNotFound extends RuntimeException implements GeographyException {
        public SiteNotFound(UUID id) {
            super("Site not found: " + id);
        }
    }

    /**
     * A place-lookup {@code ref} that cannot be redeemed: unknown or expired, or the lookup budget
     * for the day is spent. The traveller picks one of the listed results instead.
     */
    final class PlaceRefUnknown extends RuntimeException implements GeographyException {
        public PlaceRefUnknown(String ref) {
            super("Unknown place reference: " + ref);
        }
    }

    /**
     * The city has no polygon yet (a row from before the GEO REFACTOR), so anything that must lie
     * inside it — creating an area, drawing an area's polygon — cannot be checked. Draw the city first.
     */
    final class CityPolygonMissing extends RuntimeException implements GeographyException {
        public CityPolygonMissing(UUID cityId) {
            super("City " + cityId + " has no polygon yet — draw the city polygon before adding areas");
        }
    }
}
