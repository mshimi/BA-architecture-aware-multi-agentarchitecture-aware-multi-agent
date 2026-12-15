package com.example.demo.content.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.faq.Faq;
import com.example.demo.content.internal.domain.faq.FaqCategory;
import com.example.demo.content.internal.domain.faq.FaqRepository;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The FAQ page search: category filtering is any-of, free text matches question or answer, the two combine, and the
 * category facet is counted over the free-text result but <em>before</em> categories narrow it — so selecting one
 * chip doesn't wipe the counts off the others.
 */
class FaqSearchQueriesTest {

    private static Translated<String> en(String value) {
        return new Translated<>(Map.of(Language.ENGLISH, value));
    }

    private static Translated<String> enDe(String english, String german) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german));
    }

    /** Two BOOKING, one PAYMENT, one TRANSFERS — plus an inactive one that must never surface. */
    private static final List<Faq> ACTIVE = List.of(
            Faq.of(UUID.randomUUID(), FaqCategory.BOOKING, en("How do I book a tour?"), en("Pick a date and pay."), 1),
            Faq.of(UUID.randomUUID(), FaqCategory.BOOKING, en("Can I book for a group?"),
                    en("Yes, up to twelve people."), 2),
            Faq.of(UUID.randomUUID(), FaqCategory.PAYMENT, en("Which cards do you take?"),
                    en("Visa and Mastercard."), 3),
            Faq.of(UUID.randomUUID(), FaqCategory.TRANSFERS,
                    enDe("How do airport transfers work?", "Wie funktionieren Flughafentransfers?"),
                    enDe("Your driver tracks your flight.", "Ihr Fahrer verfolgt Ihren Flug."), 4));

    private final FaqQueries queries = new FaqQueries(new StubRepository(ACTIVE));

    @Test
    void noFiltersReturnsEveryActiveFaqWithAFacetPerNonEmptyCategory() {
        FaqPageView view = queries.search(FaqSearch.all());

        assertThat(view.items()).hasSize(4);
        assertThat(view.total()).isEqualTo(4);
        assertThat(view.categories())
                .extracting(FaqPageView.CategoryCount::category, FaqPageView.CategoryCount::count)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(FaqCategory.BOOKING, 2),
                        org.assertj.core.groups.Tuple.tuple(FaqCategory.PAYMENT, 1),
                        org.assertj.core.groups.Tuple.tuple(FaqCategory.TRANSFERS, 1));
        // Categories with nothing in them are omitted, so the page never renders a chip that leads nowhere.
        assertThat(view.categories()).extracting(FaqPageView.CategoryCount::category)
                .doesNotContain(FaqCategory.CANCELLATION, FaqCategory.SUPPORT, FaqCategory.GENERAL);
    }

    @Test
    void categoryFilterIsAnyOf() {
        FaqPageView view = queries.search(
                new FaqSearch(Set.of(FaqCategory.BOOKING, FaqCategory.PAYMENT), null, null));

        assertThat(view.items()).hasSize(3);
        assertThat(view.items()).extracting(FaqView::category)
                .containsOnly(FaqCategory.BOOKING, FaqCategory.PAYMENT);
    }

    /** The whole point of counting the facet before the category filter — the other chips keep their counts. */
    @Test
    void facetIgnoresTheCategoryFilterSoOtherChipsKeepTheirCounts() {
        FaqPageView view = queries.search(new FaqSearch(Set.of(FaqCategory.PAYMENT), null, null));

        assertThat(view.items()).hasSize(1);
        assertThat(view.categories())
                .extracting(FaqPageView.CategoryCount::category, FaqPageView.CategoryCount::count)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(FaqCategory.BOOKING, 2),
                        org.assertj.core.groups.Tuple.tuple(FaqCategory.PAYMENT, 1),
                        org.assertj.core.groups.Tuple.tuple(FaqCategory.TRANSFERS, 1));
    }

    @Test
    void freeTextMatchesQuestionOrAnswerCaseInsensitively() {
        assertThat(queries.search(new FaqSearch(null, "GROUP", null)).items()).hasSize(1);
        // "Mastercard" appears only in an answer.
        assertThat(queries.search(new FaqSearch(null, "mastercard", null)).items()).hasSize(1);
        assertThat(queries.search(new FaqSearch(null, "nothing here", null)).items()).isEmpty();
    }

    @Test
    void freeTextAndCategoryCombineAndTheFacetReflectsTheQuery() {
        FaqPageView view = queries.search(new FaqSearch(Set.of(FaqCategory.BOOKING), "book", null));

        assertThat(view.items()).hasSize(2);
        // Only BOOKING matches "book", so the facet has collapsed to it — the query narrows the facet, the category
        // filter does not.
        assertThat(view.categories()).extracting(FaqPageView.CategoryCount::category)
                .containsExactly(FaqCategory.BOOKING);
    }

    @Test
    void aLanguageNarrowsTheTextMatchWhileNoLanguageMatchesAnyTranslation() {
        // German text, searched with no language → found; searched as German → found.
        assertThat(queries.search(new FaqSearch(null, "Flughafentransfers", null)).items()).hasSize(1);
        assertThat(queries.search(new FaqSearch(null, "Flughafentransfers", Language.GERMAN)).items()).hasSize(1);
        // Searched as Italian, the German text is out of scope — and the English fallback doesn't contain it either.
        assertThat(queries.search(new FaqSearch(null, "Flughafentransfers", Language.ITALIAN)).items()).isEmpty();
        // A language with no translation still matches through the English fallback.
        assertThat(queries.search(new FaqSearch(null, "airport", Language.ITALIAN)).items()).hasSize(1);
    }

    @Test
    void blankAndNullFiltersAreTreatedAsNoFilter() {
        assertThat(queries.search(new FaqSearch(null, "   ", null)).items()).hasSize(4);
        assertThat(queries.search(new FaqSearch(Set.of(), null, null)).items()).hasSize(4);
    }

    /** Serves a fixed active list; every other method is unused by {@link FaqQueries#search}. */
    private record StubRepository(List<Faq> active) implements FaqRepository {

        @Override
        public List<Faq> findActiveOrdered() {
            return active;
        }

        @Override
        public long count() {
            return active.size();
        }

        @Override
        public List<Faq> findAllOrdered() {
            return active;
        }

        @Override
        public Optional<Faq> findById(UUID id) {
            return active.stream().filter(faq -> faq.id().equals(id)).findFirst();
        }

        @Override
        public List<Faq> findAllById(Collection<UUID> ids) {
            return active.stream().filter(faq -> ids.contains(faq.id())).toList();
        }

        @Override
        public int maxSortOrder() {
            return active.size();
        }

        @Override
        public Faq save(Faq faq) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Faq> saveAll(Collection<Faq> faqs) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void deleteById(UUID id) {
            throw new UnsupportedOperationException();
        }
    }
}
