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
 * The long-form description of an {@link Excursion} (the big description block on the storefront) —
 * per-language, each a validated {@link Value}. A standalone value object with an {@link #of} factory
 * (mirroring {@link Title}); kept apart from {@link ExcursionContent} so it can live in its own column.
 */
public record LongDescription(Translated<Value> text) implements Serializable, Localized {

    public LongDescription {
        Objects.requireNonNull(text, "long description text must not be null");
    }

    @Override
    public Set<Language> getLanguages() {
        return text.raw().keySet();
    }

    /**
     * Build a {@link LongDescription} from the per-language texts: each non-blank {@code String} becomes a
     * validated {@link Value}. The long description is optional — a {@code null} input (or one whose values are
     * all blank) yields an <em>empty</em> {@code LongDescription}; a blank value simply drops that language.
     * Used to (re)build the long description on create / update.
     */
    public static LongDescription of(Translated<String> texts) {
        Map<Language, Value> mapped = new EnumMap<>(Language.class);
        if (texts != null) {
            texts.raw().forEach((language, value) -> {
                if (value != null && !value.isBlank()) {
                    mapped.put(language, new Value(value));
                }
            });
        }
        return new LongDescription(new Translated<>(mapped));
    }

    /**
     * A long description text for a single language — required, non-blank, and at most {@link #MAX_LENGTH}
     * characters.
     */
    public record Value(String value) implements Serializable {

        /** Maximum length of a long description, in characters. */
        public static final int MAX_LENGTH = 5000;

        public Value {
            Objects.requireNonNull(value, "longDescription must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("longDescription must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("longDescription must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }
}