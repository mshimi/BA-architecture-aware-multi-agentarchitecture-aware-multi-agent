package com.example.demo.excursionref;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read model for the {@code Tag} aggregate, as a sealed interface over its two shapes: a lightweight
 * {@link Summary} (lists / search default) and the full {@link Detail} (single fetch default). Both expose
 * the common accessors; resolve the translated name with {@link #name(Language)} (English fallback).
 */
public sealed interface TagView permits TagView.Summary, TagView.Detail {

    UUID id();

    String slug();

    Translated<String> name();

    default String name(Language language) {
        return name().get(language);
    }

    /** Lightweight projection for tables / pickers. */
    record Summary(UUID id, String slug, Translated<String> name) implements TagView {
    }

    /** Full projection for the detail view. */
    record Detail(UUID id, String slug, boolean active, Translated<String> name) implements TagView {
    }
}
