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
 * The title of an {@link Excursion} — per-language, each a validated {@link Value}. A standalone value object
 * with an {@link #of} factory (mirroring {@link LongDescription}); a part of {@link ExcursionContent}.
 */
public record Title( Translated<Value> text) implements Serializable, Localized {

    public Title {
        Objects.requireNonNull(text, "title text must not be null");
    }

    @Override
    public Set<Language> getLanguages() {
        return text.raw().keySet();
    }

    /**
     * Build a {@link Title} from the per-language texts: each {@code String} becomes a validated {@link Value}.
     * An English title is mandatory. Used to (re)build the title on create / update.
     */
    public static Title of(Translated<String> texts) {
        Objects.requireNonNull(texts, "texts must not be null");
        Map<Language, Value> mapped = new EnumMap<>(Language.class);
        texts.raw().forEach((language, value) -> mapped.put(language, new Value(value)));
        if (!mapped.containsKey(Language.ENGLISH)) {
            throw new ExcursionException.EnglishTitleRequired();
        }
        return new Title(new Translated<>(mapped));
    }

    /** A title text for a single language — required, non-blank, and at most {@link #MAX_LENGTH} characters. */
    public record Value( String value) implements Serializable {

        /** Maximum length of a title, in characters. */
        public static final int MAX_LENGTH = 150;

        public Value {
            Objects.requireNonNull(value, "title must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("title must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("title must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }
}