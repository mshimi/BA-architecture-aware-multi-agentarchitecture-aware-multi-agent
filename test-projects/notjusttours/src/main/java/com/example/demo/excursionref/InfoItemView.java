package com.example.demo.excursionref;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read model for the {@code InfoItem} aggregate, as a sealed interface over its two shapes: a lightweight
 * {@link Summary} (lists / search default) and the full {@link Detail} (single fetch default). Both expose
 * the common accessors; resolve the translated text with {@link #text(Language)} (English fallback).
 */
public sealed interface InfoItemView permits InfoItemView.Summary, InfoItemView.Detail {

    UUID id();

    InfoType type();

    Translated<String> text();

    /** Position within the type in the admin-arranged global order (0 = first). */
    int sortOrder();

    default String text(Language language) {
        return text().get(language);
    }

    /** Lightweight projection for tables / pickers. */
    record Summary(UUID id, InfoType type, Translated<String> text, int sortOrder) implements InfoItemView {
    }

    /** Full projection for the detail view. */
    record Detail(UUID id, InfoType type, boolean active, int sortOrder, Translated<String> text)
            implements InfoItemView {
    }
}
