package com.example.demo.geography;

/**
 * A total / active / inactive count triple for one level of the geography hierarchy. Used by the admin dashboard
 * stats endpoints ({@link CountryStats}, {@link CityStats}, {@link AreaStats}, {@link LocationStats},
 * {@link SiteStats}).
 *
 * @param total    all rows at this level (within the requested scope)
 * @param active   how many are active
 * @param inactive how many are inactive ({@code total - active})
 */
public record Counts(long total, long active, long inactive) {

    /** Build from a total and an active count; the inactive count is derived. */
    public static Counts of(long total, long active) {
        return new Counts(total, active, total - active);
    }
}
