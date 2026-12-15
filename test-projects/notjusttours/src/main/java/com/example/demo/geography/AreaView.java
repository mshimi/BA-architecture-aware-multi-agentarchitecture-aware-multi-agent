package com.example.demo.geography;

import java.util.UUID;

/**
 * Read models for an area under a city (plain English name, no translation). A sealed interface over the
 * lightweight {@link Summary} and the full {@link Detail}, which embeds the parent city and country
 * summaries.
 */
public sealed interface AreaView permits AreaView.Summary, AreaView.Detail {

    UUID id();

    String slug();

    String name();

    /** Lightweight area view (identity + parent city id + sort order + name). */
    record Summary(UUID id, UUID cityId, String slug, int sortOrder, String name) implements AreaView {
    }

    /** Full area view, including the parent city and country summaries. */
    record Detail(UUID id, String slug, boolean active, int sortOrder, String name,
                  CityView.Summary city, CountryView.Summary country,
                  /** The drawn outline — {@code null} on rows from before the GEO REFACTOR, until drawn. */
                  Polygon polygon) implements AreaView {
    }
}
