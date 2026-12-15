package com.example.demo.catalog.internal.queries.inputs;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.language.Language;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;

/**
 * Filter for the live-excursions storefront listing on the read side — the criteria a live grid / search narrows
 * by. Built with the {@link LiveExcursionSearchBuilder builder} so a caller can combine any subset of the optional
 * criteria; an unset ({@code null}) criterion means "do not filter on it", and the set criteria combine with AND:
 * {@snippet :
 * LiveExcursionSearch.builder()
 *         .title("felucca", Language.ENGLISH)
 *         .guideLanguages(Set.of(Language.ENGLISH, Language.GERMAN))
 *         .build();
 * }
 *
 * <p><strong>The filters.</strong> The {@link TitleFilter title} (a case-insensitive
 * "contains" term, scoped to one {@link Language} or across any translation), the {@link #guideLanguages guide
 * languages} (match <em>any of</em> the given languages), the {@link #contentLanguage content language} (the single
 * marketing language the content must be offered in), the {@link #categoryIds categories} (match <em>any of</em>
 * the given category ids), the tri-state {@link #offersTransfer transfer-offered} flag, and the
 * {@link #transferAreaIds transfer areas} (an area transfer for <em>any of</em> them, or transfer unavailable), the
 * {@link #cityId city}, the {@link #type excursion type} ({@code SHARED} / {@code PRIVATE}, or all), the
 * {@link #supplierId supplier}, the {@link #priceRange price range} (on the effective from-price), the
 * {@link #durationRange duration range} (minutes), the {@link #availableOn available-on date} (among the live
 * projection's sellable dates), the tri-state {@link #hasOffer has-offer} flag, the tri-state
 * {@link #childrenAllowed children-allowed} flag, and the {@link #slugs slugs} (match <em>any of</em> the given
 * storefront slugs — the exact-set lookup the wishlist runs). More filters (rating, tags, top-seller, …) as the
 * paged live listing ({@code LiveExcursionQueries.getPaginated}) grows.
 */
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class LiveExcursionSearch {

    private final TitleFilter title;
    private final Set<Language> guideLanguages;
    private final Language contentLanguage;
    private final Set<UUID> categoryIds;
    private final Boolean offersTransfer;
    private final Set<UUID> transferAreaIds;
    private final UUID cityId;
    private final ExcursionType type;
    private final UUID supplierId;
    private final PriceRange priceRange;
    private final DurationRange durationRange;
    private final Boolean hasOffer;
    private final Boolean childrenAllowed;
    private final LocalDate availableOn;
    private final Set<String> slugs;

    /** An unfiltered search — matches every live excursion (no criteria applied). */
    public static LiveExcursionSearch empty() {
        return builder().build();
    }

    /** The title filter, or {@code null} when titles are not filtered. */
    public TitleFilter title() {
        return title;
    }

    /**
     * The guide languages to match <strong>any of</strong>, or {@code null} when guide language is not filtered.
     * Never an empty set (an empty selection clears the filter).
     */
    public Set<Language> guideLanguages() {
        return guideLanguages;
    }

    /**
     * The single content (marketing) language the excursion must be offered in, or {@code null} when content
     * language is not filtered. Matches when the excursion's content languages include this one.
     */
    public Language contentLanguage() {
        return contentLanguage;
    }

    /**
     * The category ids to match <strong>any of</strong>, or {@code null} when category is not filtered. Never an
     * empty set (an empty selection clears the filter).
     */
    public Set<UUID> categoryIds() {
        return categoryIds;
    }

    /**
     * Tri-state transfer-offered filter: {@code true} keeps excursions whose transfer requirement is
     * {@code OPTIONAL} or {@code REQUIRED} (a transfer is offered), {@code false} keeps only {@code UNAVAILABLE}
     * (no transfer), and {@code null} does not filter.
     */
    public Boolean offersTransfer() {
        return offersTransfer;
    }

    /**
     * Area ids to match a transfer for, or {@code null} when not filtered (never an empty set). An excursion
     * matches when it has an area transfer for <strong>any of</strong> these areas <em>or</em> its transfer is
     * {@code UNAVAILABLE} (it needs none) — so a customer in one of these areas can book it either way.
     */
    public Set<UUID> transferAreaIds() {
        return transferAreaIds;
    }

    /** The city the excursion must be in ({@code excursions.city_id}), or {@code null} when city is not filtered. */
    public UUID cityId() {
        return cityId;
    }

    /** The excursion type to match — {@code SHARED} or {@code PRIVATE} — or {@code null} for all types. */
    public ExcursionType type() {
        return type;
    }

    /** The supplier the excursion must belong to ({@code excursions.supplier_id}), or {@code null} when not filtered. */
    public UUID supplierId() {
        return supplierId;
    }

    /** The effective from-price range the excursion must fall in, or {@code null} when price is not filtered. */
    public PriceRange priceRange() {
        return priceRange;
    }

    /** The duration range (in minutes) the excursion must fall in, or {@code null} when duration is not filtered. */
    public DurationRange durationRange() {
        return durationRange;
    }

    /**
     * The date the excursion must be sellable on (have a scheduled, priced, bookable departure), matched against the
     * live projection's precomputed sellable dates, or {@code null} when availability is not filtered.
     */
    public LocalDate availableOn() {
        return availableOn;
    }

    /**
     * Tri-state offer filter: {@code true} keeps only excursions with an active offer (a discounted from-price),
     * {@code false} keeps only those without, and {@code null} does not filter.
     */
    public Boolean hasOffer() {
        return hasOffer;
    }

    /**
     * Tri-state children-allowed filter: {@code true} / {@code false} to filter on
     * {@code excursions.children_allowed}, {@code null} for either.
     */
    public Boolean childrenAllowed() {
        return childrenAllowed;
    }

    /**
     * The storefront slugs to match <strong>any of</strong>, or {@code null} when slug is not filtered. Never an
     * empty set (an empty selection clears the filter).
     *
     * <p>Unlike every other criterion here this one does not narrow a browse — it names an exact set the caller
     * already holds, and the answer is the subset of it that is <em>currently live</em>. That is what the
     * wishlist needs: the visitor's likes are slugs, and a like whose excursion has since been unpublished must
     * simply not come back.
     */
    public Set<String> slugs() {
        return slugs;
    }

    /**
     * Builder for {@link LiveExcursionSearch} — set only the criteria you filter on. {@link #title(String)} /
     * {@link #title(String, Language)} are conveniences over the raw {@code TitleFilter}; {@link #guideLanguages} is
     * normalized to the any-of set (a {@code null} / empty selection clears the criterion, otherwise an immutable
     * copy is kept).
     */
    public static class LiveExcursionSearchBuilder {

        /** Title contains {@code term} in <strong>any</strong> language. */
        public LiveExcursionSearchBuilder title(String term) {
            this.title = TitleFilter.anyLanguage(term);
            return this;
        }

        /** Title contains {@code term} in the given {@code language} only. */
        public LiveExcursionSearchBuilder title(String term, Language language) {
            this.title = TitleFilter.inLanguage(term, language);
            return this;
        }

        /** Match <strong>any of</strong> the given guide {@code languages} (overlap); {@code null} / empty clears it. */
        public LiveExcursionSearchBuilder guideLanguages(Set<Language> languages) {
            this.guideLanguages = languages == null || languages.isEmpty() ? null : Set.copyOf(languages);
            return this;
        }

        /** Match excursions having <strong>any of</strong> the given {@code categoryIds} (overlap); {@code null} / empty clears it. */
        public LiveExcursionSearchBuilder categoryIds(Set<UUID> categoryIds) {
            this.categoryIds = categoryIds == null || categoryIds.isEmpty() ? null : Set.copyOf(categoryIds);
            return this;
        }

        /**
         * Match excursions offering a transfer for <strong>any of</strong> the given {@code areaIds} — or whose
         * transfer is unavailable (they need none). {@code null} / empty clears it.
         */
        public LiveExcursionSearchBuilder transferAreaIds(Set<UUID> areaIds) {
            this.transferAreaIds = areaIds == null || areaIds.isEmpty() ? null : Set.copyOf(areaIds);
            return this;
        }

        /**
         * Match <strong>any of</strong> the given storefront {@code slugs}; {@code null} / empty clears it.
         *
         * <p>Note what an empty set means here, because it is the opposite of what a caller naming an exact set
         * usually wants: clearing the criterion returns <em>every</em> live excursion, not none. A caller with an
         * empty selection (a visitor who has liked nothing) must skip the query, not run it with no slugs.
         */
        public LiveExcursionSearchBuilder slugs(Set<String> slugs) {
            this.slugs = slugs == null || slugs.isEmpty() ? null : Set.copyOf(slugs);
            return this;
        }
    }

    /**
     * An (inclusive) range on the excursion's <em>effective</em> "from …" price — the after-offer price when an
     * offer applies, otherwise the list price. {@code min} and {@code max} are each optional (an open-ended range),
     * but at least one must be set and {@code min} must not exceed {@code max}. The amount is compared as-is (the
     * storefront is assumed to operate in a single display currency).
     */
    public record PriceRange(BigDecimal min, BigDecimal max) {

        public PriceRange {
            if (min == null && max == null) {
                throw new IllegalArgumentException("a price range needs a min or a max");
            }
            if (min != null && max != null && min.compareTo(max) > 0) {
                throw new IllegalArgumentException("price range min must not exceed max");
            }
        }

        /** A closed range {@code [min, max]}. */
        public static PriceRange of(BigDecimal min, BigDecimal max) {
            return new PriceRange(min, max);
        }

        /** An open-ended range from {@code min} up. */
        public static PriceRange atLeast(BigDecimal min) {
            return new PriceRange(Objects.requireNonNull(min, "min must not be null"), null);
        }

        /** An open-ended range up to {@code max}. */
        public static PriceRange atMost(BigDecimal max) {
            return new PriceRange(null, Objects.requireNonNull(max, "max must not be null"));
        }
    }

    /**
     * An (inclusive) range on the excursion's duration in minutes ({@code excursions.duration_minutes}). {@code min}
     * and {@code max} are each optional (an open-ended range), but at least one must be set and {@code min} must not
     * exceed {@code max}. Used for the storefront "length" buckets (e.g. under 3h / half day / full day).
     */
    public record DurationRange(Integer minMinutes, Integer maxMinutes) {

        public DurationRange {
            if (minMinutes == null && maxMinutes == null) {
                throw new IllegalArgumentException("a duration range needs a min or a max");
            }
            if (minMinutes != null && maxMinutes != null && minMinutes > maxMinutes) {
                throw new IllegalArgumentException("duration range min must not exceed max");
            }
        }

        /** A closed range {@code [min, max]} minutes. */
        public static DurationRange of(Integer min, Integer max) {
            return new DurationRange(min, max);
        }

        /** An open-ended range from {@code min} minutes up. */
        public static DurationRange atLeast(int min) {
            return new DurationRange(min, null);
        }

        /** An open-ended range up to {@code max} minutes. */
        public static DurationRange atMost(int max) {
            return new DurationRange(null, max);
        }
    }

    /**
     * A case-insensitive "contains" filter on the excursion title. {@code language} is optional: when set the match
     * is scoped to that language's title, and when {@code null} it spans any translation. {@code term} is the
     * (trimmed, non-blank) substring to look for.
     */
    public record TitleFilter(String term, Language language) {

        public TitleFilter {
            if (term == null || term.isBlank()) {
                throw new IllegalArgumentException("title filter term must not be blank");
            }
            term = term.trim();
        }

        /** Match {@code term} against any translation of the title. */
        public static TitleFilter anyLanguage(String term) {
            return new TitleFilter(term, null);
        }

        /** Match {@code term} against the given {@code language}'s title only. */
        public static TitleFilter inLanguage(String term, Language language) {
            return new TitleFilter(term, Objects.requireNonNull(language, "language must not be null"));
        }

        /** Whether the match is scoped to {@link #language} ({@code true}) or spans any translation ({@code false}). */
        public boolean hasLanguage() {
            return language != null;
        }
    }
}
