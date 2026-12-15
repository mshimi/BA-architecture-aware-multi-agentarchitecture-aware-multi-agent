package com.example.demo.geography;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read models for a city under a country. A sealed interface over the lightweight {@link Summary} and the
 * full {@link Detail}, which embeds the parent {@link CountryView.Summary}. Resolve the name with
 * {@link #name(Language)} (English fallback).
 *
 * <p>Both carry {@code zoneId} — the IANA zone the city's products run on. It is on {@link Summary} rather than
 * only {@link Detail} because the callers that need it most are pricing and cancellation paths reading a city by
 * id, and forcing those onto the heavier view (which loads the parent country) to learn one string would be a
 * query per quote for nothing.
 */
public sealed interface CityView permits CityView.Summary, CityView.Detail {

    UUID id();

    String slug();

    Translated<String> name();

    default String name(Language language) {
        return name().get(language);
    }

    /** Lightweight city view (identity + parent country id + sort order + display name + time zone). */
    record Summary(UUID id, UUID countryId, String slug, int sortOrder, Translated<String> name, String zoneId)
            implements CityView {
    }

    /** Full city view, including the parent country summary. */
    record Detail(UUID id, String slug, boolean active, int sortOrder, UUID coverImageId,
                  Translated<String> name, CountryView.Summary country, String zoneId,
                  /** The drawn outline — {@code null} on rows from before the GEO REFACTOR, until drawn. */
                  Polygon polygon) implements CityView {
    }
}
