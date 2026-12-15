package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.language.Language;
import java.io.Serializable;
import java.util.Set;

/**
 * The languages an {@link ExcursionContent} is fully translated in — i.e. present in the (required) title and in
 * every populated content field. Derived from the content on demand (recomputed whenever the content is built
 * or copied), never stored independently. A pure value — no behaviour.
 */
public record CompletedLanguages(Set<Language> languages) implements Serializable {

    public CompletedLanguages {
        languages = (languages == null) ? Set.of() : Set.copyOf(languages);
    }
}