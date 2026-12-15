package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.ExcursionRefSearch;
import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.InfoType;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.TagView;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import com.example.demo.shared.web.PageClamp;

/**
 * Read-side handler implementing the module's single {@link ExcursionRefQueries}, backed by a cached full
 * {@code Detail} list per aggregate type ({@link ExcursionRefDetailCache}). Everything — list, active-only,
 * by-id, by-type and search (filter / sort / paginate) — is derived <strong>in memory</strong> from those
 * lists; the page slice is emitted as {@code Detail}s ({@code detailed}) or mapped to {@code Summary}s. The
 * cached lists are read-only, so every derivation goes through fresh streams and never mutates them.
 */
@Queries
class ExcursionRefQueriesHandler implements ExcursionRefQueries {

    private final ExcursionRefDetailCache cache;

    ExcursionRefQueriesHandler(ExcursionRefDetailCache cache) {
        this.cache = cache;
    }

    // ── Category ──────────────────────────────────────────────────────────────────

    @Override
    public List<CategoryView.Summary> categories() {
        return cache.categories().stream().map(ExcursionRefQueriesHandler::toCategorySummary).toList();
    }

    @Override
    public List<CategoryView.Summary> activeCategories() {
        return cache.categories().stream().filter(CategoryView.Detail::active)
                .map(ExcursionRefQueriesHandler::toCategorySummary).toList();
    }

    @Override
    public Optional<CategoryView.Summary> categorySummary(UUID id) {
        return category(id).map(ExcursionRefQueriesHandler::toCategorySummary);
    }

    @Override
    public Optional<CategoryView.Detail> category(UUID id) {
        return cache.categories().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public Page<CategoryView> searchCategories(ExcursionRefSearch.Category criteria, boolean detailed) {
        ExcursionRefSearch.Category c = criteria != null ? criteria
                : new ExcursionRefSearch.Category(null, null, null, false, 0, 0);
        String query = normalize(c.query());
        ExcursionRefSearch.Category.Sort sort = c.sort() != null ? c.sort() : ExcursionRefSearch.Category.Sort.SORT_ORDER;

        List<CategoryView.Detail> matched = cache.categories().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> query.isEmpty() || slugMatches(v.slug(), query) || translationMatches(v.name(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(CategoryView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case SORT_ORDER -> Comparator.comparingInt(CategoryView.Detail::sortOrder)
                            .thenComparing(CategoryView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, ExcursionRefQueriesHandler::toCategorySummary, c.page(), c.size());
    }

    @Override
    public List<CategoryView.Detail> categoryDetails() {
        return List.copyOf(cache.categories());
    }

    private static CategoryView.Summary toCategorySummary(CategoryView.Detail v) {
        return new CategoryView.Summary(v.id(), v.slug(), v.name(), v.sortOrder());
    }

    // ── Tag ───────────────────────────────────────────────────────────────────────

    @Override
    public List<TagView.Summary> tags() {
        return cache.tags().stream().map(ExcursionRefQueriesHandler::toTagSummary).toList();
    }

    @Override
    public List<TagView.Summary> activeTags() {
        return cache.tags().stream().filter(TagView.Detail::active)
                .map(ExcursionRefQueriesHandler::toTagSummary).toList();
    }

    @Override
    public Optional<TagView.Summary> tagSummary(UUID id) {
        return tag(id).map(ExcursionRefQueriesHandler::toTagSummary);
    }

    @Override
    public Optional<TagView.Detail> tag(UUID id) {
        return cache.tags().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public Page<TagView> searchTags(ExcursionRefSearch.Tag criteria, boolean detailed) {
        ExcursionRefSearch.Tag c = criteria != null ? criteria
                : new ExcursionRefSearch.Tag(null, null, null, false, 0, 0);
        String query = normalize(c.query());
        ExcursionRefSearch.Tag.Sort sort = c.sort() != null ? c.sort() : ExcursionRefSearch.Tag.Sort.SLUG;

        List<TagView.Detail> matched = cache.tags().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> query.isEmpty()
                        || slugMatches(v.slug(), query)
                        || translationMatches(v.name(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(TagView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    // NAME orders by the English text (the admin table's display default); slug tiebreaks for
                    // stable paging when two tags share an English name.
                    case NAME -> Comparator
                            .comparing((TagView.Detail v) -> englishOrEmpty(v.name()), String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(TagView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, ExcursionRefQueriesHandler::toTagSummary, c.page(), c.size());
    }

    private static TagView.Summary toTagSummary(TagView.Detail v) {
        return new TagView.Summary(v.id(), v.slug(), v.name());
    }

    // ── InfoItem ────────────────────────────────────────────────────────────────

    @Override
    public List<InfoItemView.Summary> infoItems() {
        return cache.infoItems().stream().map(ExcursionRefQueriesHandler::toInfoItemSummary).toList();
    }

    @Override
    public List<InfoItemView.Summary> activeInfoItems() {
        return cache.infoItems().stream().filter(InfoItemView.Detail::active)
                .map(ExcursionRefQueriesHandler::toInfoItemSummary).toList();
    }

    @Override
    public List<InfoItemView.Summary> infoItemsByType(InfoType type) {
        return cache.infoItems().stream().filter(v -> v.type() == type)
                .map(ExcursionRefQueriesHandler::toInfoItemSummary).toList();
    }

    @Override
    public Optional<InfoItemView.Summary> infoItemSummary(UUID id) {
        return infoItem(id).map(ExcursionRefQueriesHandler::toInfoItemSummary);
    }

    @Override
    public Optional<InfoItemView.Detail> infoItem(UUID id) {
        return cache.infoItems().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public Page<InfoItemView> searchInfoItems(ExcursionRefSearch.InfoItem criteria, boolean detailed) {
        ExcursionRefSearch.InfoItem c = criteria != null ? criteria
                : new ExcursionRefSearch.InfoItem(null, null, null, null, false, 0, 0);
        String query = normalize(c.query());
        ExcursionRefSearch.InfoItem.Sort sort = c.sort() != null ? c.sort() : ExcursionRefSearch.InfoItem.Sort.SORT_ORDER;

        List<InfoItemView.Detail> matched = cache.infoItems().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> c.type() == null || v.type() == c.type())
                .filter(v -> query.isEmpty() || translationMatches(v.text(), query))
                .sorted(direction(switch (sort) {
                    // Positions are a sequence per type, so a bare sortOrder interleaves types; the tiebreaks make
                    // paging stable (Q: this used to be sortOrder alone).
                    case SORT_ORDER -> Comparator.comparingInt(InfoItemView.Detail::sortOrder)
                            .thenComparing((InfoItemView.Detail v) -> v.type().name())
                            .thenComparing(v -> v.id().toString());
                    case TYPE -> Comparator.comparing((InfoItemView.Detail v) -> v.type().name())
                            .thenComparingInt(InfoItemView.Detail::sortOrder)
                            .thenComparing(v -> v.id().toString());
                }, c.desc()))
                .toList();
        return page(matched, detailed, ExcursionRefQueriesHandler::toInfoItemSummary, c.page(), c.size());
    }

    @Override
    public List<InfoItemView.Detail> infoItemDetails(InfoType type) {
        return cache.infoItems().stream().filter(v -> v.type() == type).toList();
    }

    private static InfoItemView.Summary toInfoItemSummary(InfoItemView.Detail v) {
        return new InfoItemView.Summary(v.id(), v.type(), v.text(), v.sortOrder());
    }

    // ── ReviewPoint ─────────────────────────────────────────────────────────────

    @Override
    public List<ReviewPointView.Summary> reviewPoints() {
        return cache.reviewPoints().stream().map(ExcursionRefQueriesHandler::toReviewPointSummary).toList();
    }

    @Override
    public List<ReviewPointView.Summary> activeReviewPoints() {
        return cache.reviewPoints().stream().filter(ReviewPointView.Detail::active)
                .map(ExcursionRefQueriesHandler::toReviewPointSummary).toList();
    }

    @Override
    public Optional<ReviewPointView.Summary> reviewPointSummary(UUID id) {
        return reviewPoint(id).map(ExcursionRefQueriesHandler::toReviewPointSummary);
    }

    @Override
    public Optional<ReviewPointView.Detail> reviewPoint(UUID id) {
        return cache.reviewPoints().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public Page<ReviewPointView> searchReviewPoints(ExcursionRefSearch.ReviewPoint criteria, boolean detailed) {
        ExcursionRefSearch.ReviewPoint c = criteria != null ? criteria
                : new ExcursionRefSearch.ReviewPoint(null, null, null, false, 0, 0);
        String query = normalize(c.query());
        ExcursionRefSearch.ReviewPoint.Sort sort = c.sort() != null ? c.sort()
                : ExcursionRefSearch.ReviewPoint.Sort.SORT_ORDER;

        List<ReviewPointView.Detail> matched = cache.reviewPoints().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> query.isEmpty() || slugMatches(v.slug(), query) || translationMatches(v.label(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(ReviewPointView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case SORT_ORDER -> Comparator.comparingInt(ReviewPointView.Detail::sortOrder)
                            .thenComparing(ReviewPointView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, ExcursionRefQueriesHandler::toReviewPointSummary, c.page(), c.size());
    }

    @Override
    public List<ReviewPointView.Detail> reviewPointDetails() {
        return List.copyOf(cache.reviewPoints());
    }

    private static ReviewPointView.Summary toReviewPointSummary(ReviewPointView.Detail v) {
        return new ReviewPointView.Summary(v.id(), v.slug(), v.iconKey(), v.label(), v.sortOrder());
    }

    // ── BookingField ────────────────────────────────────────────────────────────

    @Override
    public List<BookingFieldView.Summary> bookingFields() {
        return cache.bookingFields().stream().map(ExcursionRefQueriesHandler::toBookingFieldSummary).toList();
    }

    @Override
    public List<BookingFieldView.Summary> activeBookingFields() {
        return cache.bookingFields().stream().filter(BookingFieldView.Detail::active)
                .map(ExcursionRefQueriesHandler::toBookingFieldSummary).toList();
    }

    @Override
    public Optional<BookingFieldView.Summary> bookingFieldSummary(UUID id) {
        return bookingField(id).map(ExcursionRefQueriesHandler::toBookingFieldSummary);
    }

    @Override
    public Optional<BookingFieldView.Detail> bookingField(UUID id) {
        return cache.bookingFields().stream().filter(v -> v.id().equals(id)).findFirst();
    }

    @Override
    public Page<BookingFieldView> searchBookingFields(ExcursionRefSearch.BookingField criteria, boolean detailed) {
        ExcursionRefSearch.BookingField c = criteria != null ? criteria
                : new ExcursionRefSearch.BookingField(null, null, null, null, false, 0, 0);
        String query = normalize(c.query());
        ExcursionRefSearch.BookingField.Sort sort = c.sort() != null ? c.sort()
                : ExcursionRefSearch.BookingField.Sort.SORT_ORDER;

        List<BookingFieldView.Detail> matched = cache.bookingFields().stream()
                .filter(v -> c.active() == null || v.active() == c.active())
                .filter(v -> c.type() == null || v.type() == c.type())
                .filter(v -> query.isEmpty()
                        || v.code().toLowerCase(Locale.ROOT).contains(query)
                        || translationMatches(v.label(), query))
                .sorted(direction(switch (sort) {
                    case SORT_ORDER -> Comparator.comparingInt(BookingFieldView.Detail::sortOrder)
                            .thenComparing(BookingFieldView.Detail::code, String.CASE_INSENSITIVE_ORDER);
                    case CODE -> Comparator.comparing(BookingFieldView.Detail::code, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, ExcursionRefQueriesHandler::toBookingFieldSummary, c.page(), c.size());
    }

    private static BookingFieldView.Summary toBookingFieldSummary(BookingFieldView.Detail v) {
        return new BookingFieldView.Summary(v.id(), v.code(), v.type(), v.label());
    }

    // ── shared helpers ────────────────────────────────────────────────────────────

    private static String normalize(String query) {
        return query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean slugMatches(String slug, String query) {
        return slug.toLowerCase(Locale.ROOT).contains(query);
    }

    private static boolean translationMatches(com.example.demo.shared.domain.i18n.Translated<String> text, String query) {
        return text.raw().values().stream().anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(query));
    }

    /** The English text of {@code name}, or {@code ""} — a sort key must never throw on a gap in the data. */
    private static String englishOrEmpty(com.example.demo.shared.domain.i18n.Translated<String> name) {
        return name.getExact(com.example.demo.language.Language.ENGLISH).orElse("");
    }

    private static <T> Comparator<T> direction(Comparator<T> base, boolean desc) {
        return desc ? base.reversed() : base;
    }

    /**
     * Filter/sort happens on the full {@code Detail} list; the page slice is emitted as {@code Detail}s when
     * {@code detailed}, else mapped to {@code Summary}s. {@code S} (Detail) is a subtype of the sealed view
     * {@code V}, so details pass through unchanged.
     */
    private static <V, S extends V> Page<V> page(List<S> matched, boolean detailed,
                                                 Function<? super S, ? extends V> summariser,
                                                 int rawPage, int rawSize) {
        int page = Math.max(0, rawPage);
        int size = PageClamp.size(rawSize);
        int from = Math.min(page * size, matched.size());
        int to = Math.min(from + size, matched.size());
        List<V> items = matched.subList(from, to).stream()
                .<V>map(s -> detailed ? s : summariser.apply(s))
                .toList();
        return new Page<>(items, page, size, matched.size());
    }
}
