package com.example.demo.excursionref;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read model for the {@code ReviewPoint} aggregate, as a sealed interface over its two shapes: a
 * lightweight {@link Summary} (lists / search default) and the full {@link Detail} (single fetch default).
 * Both expose the common accessors; resolve the translated label with {@link #label(Language)} (English
 * fallback).
 */
public sealed interface ReviewPointView permits ReviewPointView.Summary, ReviewPointView.Detail {

    UUID id();

    String slug();

    String iconKey();

    Translated<String> label();

    /** Position in the admin-arranged global order (0 = first). */
    int sortOrder();

    default String label(Language language) {
        return label().get(language);
    }

    /** Lightweight projection for tables / pickers. */
    record Summary(UUID id, String slug, String iconKey, Translated<String> label, int sortOrder)
            implements ReviewPointView {
    }

    /** Full projection for the detail view. */
    record Detail(UUID id, String slug, String iconKey, boolean active, int sortOrder, Translated<String> label)
            implements ReviewPointView {
    }
}
