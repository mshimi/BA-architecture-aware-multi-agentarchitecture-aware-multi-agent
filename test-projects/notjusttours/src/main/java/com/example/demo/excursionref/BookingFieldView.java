package com.example.demo.excursionref;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.UUID;

/**
 * Read model for the {@code BookingField} aggregate, as a sealed interface over its two shapes: a
 * lightweight {@link Summary} (lists / search default) and the full {@link Detail} (single fetch default).
 * Both expose the common accessors; resolve the translated label with {@link #label(Language)} (English
 * fallback), and on the detail the placeholder / help text too.
 */
public sealed interface BookingFieldView permits BookingFieldView.Summary, BookingFieldView.Detail {

    UUID id();

    String code();

    BookingFieldType type();

    Translated<String> label();

    default String label(Language language) {
        return label().get(language);
    }

    /** Lightweight projection for tables / pickers. */
    record Summary(UUID id, String code, BookingFieldType type, Translated<String> label) implements BookingFieldView {
    }

    /** Full projection for the detail view, including the select options and the optional translated parts. */
    record Detail(UUID id, String code, BookingFieldType type, List<String> selectOptions, boolean active,
                  int sortOrder, Translated<String> label, Translated<String> placeholder, Translated<String> helpText,
                  PrefillSource prefillSource)
            implements BookingFieldView {

        public Detail {
            // Legacy rows may carry a NULL prefill_source; the read side coalesces it to NONE so every
            // consumer (module admin API included, not just the catalog/cart gateways) sees one shape (D4).
            prefillSource = prefillSource == null ? PrefillSource.NONE : prefillSource;
        }

        public String placeholder(Language language) {
            return placeholder == null ? "" : placeholder.raw().getOrDefault(language, "");
        }

        public String helpText(Language language) {
            return helpText == null ? "" : helpText.raw().getOrDefault(language, "");
        }
    }
}
