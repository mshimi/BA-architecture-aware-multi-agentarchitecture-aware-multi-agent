package com.example.demo.content.internal.queries;

import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.transaction.annotation.Transactional;

/** Reads for FAQs — the active list for the storefront and the full list for the admin. */
@Queries
public class FaqQueries {

    private final FaqRepository faqs;

    FaqQueries(FaqRepository faqs) {
        this.faqs = faqs;
    }

    /** The active FAQs, in display order — what the storefront caches and shows. */
    @Transactional(readOnly = true)
    public List<FaqView> activeFaqs() {
        return faqs.findActiveOrdered().stream().map(FaqQueries::toView).toList();
    }

    /** Every FAQ (active or not), in display order — the admin management list. */
    @Transactional(readOnly = true)
    public List<FaqView> allFaqs() {
        return faqs.findAllOrdered().stream().map(FaqQueries::toView).toList();
    }

    /**
     * The FAQ page's body — the active FAQs matching {@code search}, in display order, plus the category facet the
     * page renders its filter chips from. See {@link FaqPageView} for why the facet ignores the category filter.
     *
     * <p>Filtering happens <strong>in memory</strong> over the active FAQs rather than in SQL, for two reasons.
     * The question and answer are {@code jsonb} {@link com.example.demo.shared.domain.i18n.Translated} maps, so a
     * text match would need Postgres JSON operators for what is a table of tens of rows; and the facet has to count
     * across every category while the result set is narrowed to some, which means the unfiltered set is needed
     * anyway. If the FAQ store ever grows past a few hundred rows this is the method to push down into SQL.
     */
    @Transactional(readOnly = true)
    public FaqPageView search(FaqSearch search) {
        List<Faq> matchingQuery = faqs.findActiveOrdered().stream()
                .filter(faq -> matchesQuery(faq, search))
                .toList();

        // Facet first, over everything the free-text query kept — before categories narrow it (see FaqPageView).
        List<FaqPageView.CategoryCount> facet = Arrays.stream(FaqCategory.values())
                .map(category -> new FaqPageView.CategoryCount(category,
                        (int) matchingQuery.stream().filter(faq -> faq.category() == category).count()))
                .filter(count -> count.count() > 0)
                .toList();

        List<FaqView> items = matchingQuery.stream()
                .filter(faq -> !search.hasCategoryFilter() || search.categories().contains(faq.category()))
                .map(FaqQueries::toView)
                .toList();

        return new FaqPageView(items, facet, items.size());
    }

    /** Whether the FAQ's question or answer contains the free-text query; no query matches everything. */
    private static boolean matchesQuery(Faq faq, FaqSearch search) {
        if (!search.hasQuery()) {
            return true;
        }
        String needle = search.query().toLowerCase(Locale.ROOT);
        return contains(faq.question(), needle, search.language())
                || contains(faq.answer(), needle, search.language());
    }

    /**
     * Case-insensitive containment against one language's text, or against every translation when no language is
     * given. Uses the raw map rather than {@code get(language)} so a FAQ missing its English fallback can never
     * throw out of a read.
     */
    private static boolean contains(Translated<String> text, String needle, Language language) {
        Map<Language, String> values = text.raw();
        Collection<String> haystack = language == null
                ? values.values()
                : Stream.of(values.get(language), values.get(Language.ENGLISH))
                        .filter(Objects::nonNull)
                        .toList();
        return haystack.stream().anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(needle));
    }

    private static FaqView toView(Faq faq) {
        return new FaqView(faq.id(), faq.category(), faq.question(), faq.answer(), faq.active());
    }
}
