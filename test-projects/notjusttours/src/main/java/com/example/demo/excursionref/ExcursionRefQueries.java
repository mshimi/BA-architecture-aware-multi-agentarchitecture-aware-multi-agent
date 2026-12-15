package com.example.demo.excursionref;

import com.example.demo.shared.Page;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The single read API for the whole {@code excursionref} module (one queries reader per module). Lists /
 * by-type reads and search return lightweight {@code Summary} views; single-item reads come in two shapes —
 * {@code …Summary(id)} and {@code …(id)} (the full {@code Detail}). Search criteria are the nested records of
 * {@link ExcursionRefSearch}. An implementation lives under {@code internal/queries}.
 */
public interface ExcursionRefQueries {

    // ── Category ──────────────────────────────────────────────────────────────────

    List<CategoryView.Summary> categories();

    List<CategoryView.Summary> activeCategories();

    Optional<CategoryView.Summary> categorySummary(UUID id);

    Optional<CategoryView.Detail> category(UUID id);

    /** Flexible admin list: filter (active + text over slug/name), sort, paginate. */
    Page<CategoryView> searchCategories(ExcursionRefSearch.Category criteria, boolean detailed);

    /** Every category — active and inactive — as Detail, in canonical order (sortOrder, slug). Unpaged: the arrange view. */
    List<CategoryView.Detail> categoryDetails();

    // ── Tag ───────────────────────────────────────────────────────────────────────

    List<TagView.Summary> tags();

    List<TagView.Summary> activeTags();

    Optional<TagView.Summary> tagSummary(UUID id);

    Optional<TagView.Detail> tag(UUID id);

    /** Flexible admin list: filter (active + text over slug/name), sort, paginate. */
    Page<TagView> searchTags(ExcursionRefSearch.Tag criteria, boolean detailed);

    // ── InfoItem ────────────────────────────────────────────────────────────────

    List<InfoItemView.Summary> infoItems();

    List<InfoItemView.Summary> activeInfoItems();

    List<InfoItemView.Summary> infoItemsByType(InfoType type);

    Optional<InfoItemView.Summary> infoItemSummary(UUID id);

    Optional<InfoItemView.Detail> infoItem(UUID id);

    /** Flexible admin list: filter (active + type + text), sort, paginate. */
    Page<InfoItemView> searchInfoItems(ExcursionRefSearch.InfoItem criteria, boolean detailed);

    /** Every item of one type — active and inactive — as Detail, in canonical order. Unpaged: the arrange view. */
    List<InfoItemView.Detail> infoItemDetails(InfoType type);

    // ── ReviewPoint ─────────────────────────────────────────────────────────────

    List<ReviewPointView.Summary> reviewPoints();

    List<ReviewPointView.Summary> activeReviewPoints();

    Optional<ReviewPointView.Summary> reviewPointSummary(UUID id);

    Optional<ReviewPointView.Detail> reviewPoint(UUID id);

    /** Flexible admin list: filter (active + text over slug/label), sort, paginate. */
    Page<ReviewPointView> searchReviewPoints(ExcursionRefSearch.ReviewPoint criteria, boolean detailed);

    /** Every point — active and inactive — as Detail, in canonical order (sortOrder, slug). Unpaged: the arrange view. */
    List<ReviewPointView.Detail> reviewPointDetails();

    // ── BookingField ────────────────────────────────────────────────────────────

    List<BookingFieldView.Summary> bookingFields();

    List<BookingFieldView.Summary> activeBookingFields();

    Optional<BookingFieldView.Summary> bookingFieldSummary(UUID id);

    Optional<BookingFieldView.Detail> bookingField(UUID id);

    /** Flexible admin list: filter (active + type + text over code/label), sort, paginate. */
    Page<BookingFieldView> searchBookingFields(ExcursionRefSearch.BookingField criteria, boolean detailed);
}
