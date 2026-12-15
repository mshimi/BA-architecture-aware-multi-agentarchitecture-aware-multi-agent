package com.example.demo.geography;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read models for a country. A sealed interface over the lightweight {@link Summary} (lists / nested in a
 * child's detail) and the full {@link Detail}. Countries have no parent. Resolve the name with
 * {@link #name(Language)} (English fallback).
 */
public sealed interface CountryView permits CountryView.Summary, CountryView.Detail {

    UUID id();

    String slug();

    Translated<String> name();

    default String name(Language language) {
        return name().get(language);
    }

    /** Lightweight country view (identity + display name). */
    record Summary(UUID id, String isoCode, String slug, Translated<String> name) implements CountryView {
    }

    /** Full country view. */
    record Detail(UUID id, String isoCode, String slug, boolean active, UUID coverImageId,
                  Translated<String> name) implements CountryView {
    }
}
