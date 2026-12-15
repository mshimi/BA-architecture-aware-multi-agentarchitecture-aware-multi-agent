package com.example.demo.excursionref;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * Read model for the {@code Category} aggregate, as a sealed interface over its two shapes: a lightweight
 * {@link Summary} (lists / search default) and the full {@link Detail} (single fetch default). Both expose
 * the common accessors; resolve the translated name with {@link #name(Language)} (English fallback).
 */
public sealed interface CategoryView permits CategoryView.Summary, CategoryView.Detail {

    UUID id();

    String slug();

    Translated<String> name();

    /** Position in the admin-arranged global order (0 = first). Consumers order assigned refs by it. */
    int sortOrder();

    default String name(Language language) {
        return name().get(language);
    }

    /** Lightweight projection for tables / pickers. */
    record Summary(UUID id, String slug, Translated<String> name, int sortOrder) implements CategoryView {
    }

    /** Full projection for the detail view. */
    record Detail(UUID id, String slug, boolean active, int sortOrder, UUID coverImageId, Translated<String> name)
            implements CategoryView {
    }
}
