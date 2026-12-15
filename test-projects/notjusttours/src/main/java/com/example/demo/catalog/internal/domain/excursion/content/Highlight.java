package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.io.Serializable;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A single highlight bullet for an {@link Excursion} — a per-language {@link Value} plus an {@code order}
 * (its position in the gallery of highlights). A standalone value object with an {@link #of} factory
 * (mirroring {@link Title}); collected in {@link Highlights}. A pure value — no behaviour.
 */
public record Highlight(Translated<Value> text, int order) implements Serializable, Localized {

    public Highlight {
        Objects.requireNonNull(text, "highlight text must not be null");
        if (order < 0) {
            throw new ExcursionException.InvalidContent("order must not be negative");
        }
    }

    @Override
    public Set<Language> getLanguages() {
        return text.raw().keySet();
    }

    /**
     * Build a {@link Highlight} from the per-language texts and an order: each {@code String} becomes a
     * validated {@link Value}.
     */
    public static Highlight of(Translated<String> texts, int order) {
        Objects.requireNonNull(texts, "texts must not be null");
        Map<Language, Value> mapped = new EnumMap<>(Language.class);
        texts.raw().forEach((language, value) -> mapped.put(language, new Value(value)));
        return new Highlight(new Translated<>(mapped), order);
    }

    /** A highlight bullet for a single language — required, non-blank, and at most {@link #MAX_LENGTH} characters. */
    public record Value(String value) implements Serializable {

        /** Maximum length of a highlight bullet, in characters. */
        public static final int MAX_LENGTH = 200;

        public Value {
            Objects.requireNonNull(value, "highlight must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("highlight must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("highlight must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }
}