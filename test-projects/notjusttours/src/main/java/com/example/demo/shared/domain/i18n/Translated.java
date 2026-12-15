package com.example.demo.shared.domain.i18n;

import com.example.demo.language.Language;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Map;
import java.util.Optional;

/**
 * A generic Value Object representing a translatable field or set of fields.
 *
 * <p>On request/command inputs, validate it with the i18n constraints in this package:
 * {@link RequiredLanguages} (dynamic required set), {@link SupportedLanguages} (only existing/active
 * languages), {@link NoBlankTranslations} and {@link TranslationLength}.
 */
public class Translated<T> {

    private final Map<Language, T> translations;

    // @JsonCreator tells Spring MVC and Hibernate how to construct this VO from JSON/Forms
    @JsonCreator
    public Translated(Map<Language, T> translations) {
        this.translations = translations != null ? Map.copyOf(translations) : Map.of();
    }

    /**
     * Domain logic: Get the translation, falling back to English, or throwing an error if totally empty.
     */
    public T get(Language lang) {
        if (translations.containsKey(lang)) {
            return translations.get(lang);
        }
        return Optional.ofNullable(translations.get(Language.ENGLISH))
                .orElseThrow(() -> new IllegalStateException("No translation found and missing English fallback"));
    }

    /**
     * Exact lookup (useful for admin editors to see if a language is actually missing).
     */
    public Optional<T> getExact(Language lang) {
        return Optional.ofNullable(translations.get(lang));
    }

    // @JsonValue tells Hibernate/Postgres to store exactly this Map in the JSONB column,
    // without wrapping it in a {"translations": {...}} object.
    @JsonValue
    public Map<Language, T> raw() {
        return translations;
    }

    /**
     * Value equality on the translations themselves (F2). This is not cosmetic — the class is immutable and used
     * as a value everywhere, and identity equality had two consequences:
     *
     * <ul>
     *   <li>every {@code record} with a {@code Translated} component inherited identity comparison for it, so two
     *       structurally identical values were never equal — change detection built on record equality silently
     *       did nothing for translated fields;</li>
     *   <li>Hibernate compares a snapshot against the current value with {@code equals} at flush time for
     *       JSON-mapped and converter-mapped attributes. With identity equality that comparison always said
     *       "changed", so a merely-loaded entity was re-{@code UPDATE}d on every read-write transaction —
     *       spurious writes, and spurious {@code @PreUpdate} / version activity with them.</li>
     * </ul>
     *
     * <p>Symmetric across subclasses by construction: equality is defined against any {@code Translated}, using
     * {@code instanceof} rather than an exact-class check, because nothing here adds state a subclass could vary.
     */
    @Override
    public boolean equals(Object other) {
        return this == other
                || other instanceof Translated<?> that && translations.equals(that.translations);
    }

    @Override
    public int hashCode() {
        return translations.hashCode();
    }

    @Override
    public String toString() {
        return "Translated" + translations;
    }
}