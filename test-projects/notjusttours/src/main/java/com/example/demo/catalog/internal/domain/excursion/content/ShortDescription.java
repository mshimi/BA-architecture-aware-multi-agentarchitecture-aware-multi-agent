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
 * The short description of an {@link Excursion} — per-language, each a validated {@link Value}. A standalone
 * value object with an {@link #of} factory (mirroring {@link LongDescription}); a part of {@link ExcursionContent}.
 */
public record ShortDescription(Translated<Value> text) implements Serializable, Localized {

    public ShortDescription {
        Objects.requireNonNull(text, "short description text must not be null");
    }

    @Override
    public Set<Language> getLanguages() {
        return text.raw().keySet();
    }

    /**
     * Build a {@link ShortDescription} from the per-language texts: each non-blank {@code String} becomes a
     * validated {@link Value}. A {@code null} input (or one whose values are all blank) yields an
     * <em>empty</em> {@code ShortDescription}; a blank value simply drops that language. Used to (re)build the
     * short description on create / update.
     */
    public static ShortDescription of(Translated<String> texts) {
        Map<Language, Value> mapped = new EnumMap<>(Language.class);
        if (texts != null) {
            texts.raw().forEach((language, value) -> {
                if (value != null && !value.isBlank()) {
                    mapped.put(language, new Value(value));
                }
            });
        }
        return new ShortDescription(new Translated<>(mapped));
    }

    /**
     * A short description text for a single language — required, non-blank, and at most {@link #MAX_LENGTH}
     * characters.
     */
    public record Value(String value) implements Serializable {

        /** Maximum length of a short description, in characters. */
        public static final int MAX_LENGTH = 300;

        public Value {
            Objects.requireNonNull(value, "shortDescription must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("shortDescription must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("shortDescription must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }
}