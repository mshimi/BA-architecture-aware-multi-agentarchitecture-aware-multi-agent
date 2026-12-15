package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The ordered list of {@link Highlight}s for an {@link Excursion} — order is the list position. A nested part
 * of {@link ExcursionContent}. Immutable: the list is defensively copied on construction.
 */
public record Highlights(List<Highlight> items) implements Serializable, Localized {

    public Highlights {
        items = (items == null) ? List.of() : List.copyOf(items);
    }

    /** The languages every highlight is translated in (an empty list vacuously covers all). */
    @Override
    public Set<Language> getLanguages() {
        Set<Language> result = new HashSet<>(EnumSet.allOf(Language.class));
        for (Highlight item : items) {
            result.retainAll(item.getLanguages());
        }
        return result;
    }

    /**
     * Build {@link Highlights} from a list of per-language texts: each entry becomes a {@link Highlight} whose
     * {@code order} is its position in the list. Used to (re)build the highlights on create / update — a
     * removed entry is simply left out of the input list.
     */
    public static Highlights of(List<Translated<String>> texts) {
        Objects.requireNonNull(texts, "texts must not be null");
        List<Highlight> items = new ArrayList<>();
        for (int order = 0; order < texts.size(); order++) {
            items.add(Highlight.of(texts.get(order), order));
        }
        return new Highlights(items);
    }
}