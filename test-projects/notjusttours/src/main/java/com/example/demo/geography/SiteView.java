package com.example.demo.geography;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Set;
import java.util.UUID;

/**
 * Read models for a site under a country. A sealed interface over the lightweight {@link Summary} and the
 * full {@link Detail}, which embeds the parent {@link CountryView.Summary}. Resolve the name with
 * {@link #name(Language)} (English fallback).
 */
public sealed interface SiteView permits SiteView.Summary, SiteView.Detail {

    UUID id();

    String slug();

    Translated<String> name();

    default String name(Language language) {
        return name().get(language);
    }

    /** Lightweight site view (identity + parent country id + sea + display name). */
    record Summary(UUID id, UUID countryId, String slug, Sea sea, Translated<String> name) implements SiteView {
    }

    /** Full site view, including the parent country summary. */
    record Detail(UUID id, String slug, boolean active, double lat, double lng, Sea sea,
                  Set<Activity> activities, Translated<String> name, CountryView.Summary country) implements SiteView {
    }
}
