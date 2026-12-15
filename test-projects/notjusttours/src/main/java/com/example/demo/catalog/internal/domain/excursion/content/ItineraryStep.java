package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.io.Serializable;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A single step in an {@link Excursion}'s itinerary: a per-language {@link Title} and {@link Description}
 * plus an {@code order} (its position in {@link Itinerary}). A pure value — no behaviour.
 */
public record ItineraryStep(
        Translated<Title> title,
        Translated<Description> description,
        int order)
        implements Serializable, Localized {

    public ItineraryStep {
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(description, "description must not be null");
        if (order < 0) {
            throw new ExcursionException.InvalidContent("order must not be negative");
        }
    }

    /** The languages the step is fully translated in — present in both its title and its description. */
    @Override
    public Set<Language> getLanguages() {
        Set<Language> result = new HashSet<>(title.raw().keySet());
        result.retainAll(description.raw().keySet());
        return result;
    }

    /**
     * Build an {@link ItineraryStep} from the per-language titles and descriptions and an order: each
     * {@code String} becomes a validated {@link Title} / {@link Description}.
     */
    public static ItineraryStep of(Translated<String> titles, Translated<String> descriptions, int order) {
        Objects.requireNonNull(titles, "titles must not be null");
        Objects.requireNonNull(descriptions, "descriptions must not be null");
        Map<Language, Title> mappedTitles = new EnumMap<>(Language.class);
        titles.raw().forEach((language, value) -> mappedTitles.put(language, new Title(value)));
        Map<Language, Description> mappedDescriptions = new EnumMap<>(Language.class);
        descriptions.raw().forEach((language, value) -> mappedDescriptions.put(language, new Description(value)));
        return new ItineraryStep(new Translated<>(mappedTitles), new Translated<>(mappedDescriptions), order);
    }

    /** Raw, per-language input for one step (title + description), used when (re)building an {@link Itinerary}. */
    public record Texts(Translated<String> title, Translated<String> description) implements Serializable {
    }

    /** A step title for a single language — required, non-blank, and at most {@link #MAX_LENGTH} characters. */
    public record Title(String value) implements Serializable {

        /** Maximum length of a step title, in characters. */
        public static final int MAX_LENGTH = 150;

        public Title {
            Objects.requireNonNull(value, "title must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("title must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("title must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }

    /**
     * A step description for a single language — required, non-blank, and at most {@link #MAX_LENGTH}
     * characters.
     */
    public record Description(String value) implements Serializable {

        /** Maximum length of a step description, in characters. */
        public static final int MAX_LENGTH = 1000;

        public Description {
            Objects.requireNonNull(value, "description must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("description must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("description must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }
}