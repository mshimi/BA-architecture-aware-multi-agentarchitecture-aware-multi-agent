package com.example.demo.content.internal.queries;

import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.language.Language;
import java.util.EnumSet;
import java.util.Set;

/**
 * The criteria behind the FAQ page's list: which {@link FaqCategory categories} to keep, an optional free-text
 * {@code query}, and the {@link Language} that text is matched against.
 *
 * <p>Every field is optional and an absent one means <strong>no filter</strong> — an empty category set is "all
 * categories", not "none", and a blank query matches everything. The compact constructor normalises so callers
 * never have to distinguish null from empty.
 *
 * <p>A null {@code language} means "match any language": useful when a visitor types an English term while browsing
 * in German. Supplying one narrows the match to that language's text (falling back to English where a translation
 * is missing), which is what the storefront does so results always contain the term the visitor can actually see.
 */
public record FaqSearch(Set<FaqCategory> categories, String query, Language language) {

    public FaqSearch {
        categories = categories == null || categories.isEmpty()
                ? Set.of()
                : EnumSet.copyOf(categories);
        query = query == null || query.isBlank() ? null : query.strip();
    }

    /** No filters at all — every active FAQ, in display order. */
    public static FaqSearch all() {
        return new FaqSearch(Set.of(), null, null);
    }

    /** Whether a category filter is in force (an empty set means every category). */
    public boolean hasCategoryFilter() {
        return !categories.isEmpty();
    }

    /** Whether a free-text filter is in force. */
    public boolean hasQuery() {
        return query != null;
    }
}
