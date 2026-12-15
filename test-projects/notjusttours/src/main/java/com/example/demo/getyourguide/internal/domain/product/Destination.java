package com.example.demo.getyourguide.internal.domain.product;

/**
 * Where the source excursion runs, captured from the source at draft creation: the city name as
 * GetYourGuide expects it (UN/LOCODE name without diacritics) and the ISO 3166-1 alpha-3 country.
 * Older snapshots have no destination; the supplier adapter then falls back to the configured default.
 */
public record Destination(String city, String country) {
    public Destination {
        if (city == null || city.isBlank()) throw new IllegalArgumentException("Destination city is required");
        if (country == null || !country.matches("[A-Za-z]{3}")) throw new IllegalArgumentException("Destination country must be an ISO 3166-1 alpha-3 code");
        city = city.strip();
        country = country.toUpperCase();
    }
}
