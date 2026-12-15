package com.example.demo.review;

import com.example.demo.shared.Page;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Read API for the {@code review} module. An implementation lives under {@code internal/queries}.
 *
 * <p><strong>The stats rule:</strong> aggregates count <em>every submitted</em> review — the customer's
 * publicity consent gates showing the review itself, text moderation gates the free text, but neither
 * suppresses the numbers. {@link #publishedReviews} is the only read that applies the full visibility
 * gate (consent + admin published + text cleared).
 */
public interface ReviewQueries {

    /** Aggregate over every submitted review of this excursion, admin-seeded rows included. */
    ReviewStats statsForExcursion(UUID excursionId);

    /** Aggregate over every submitted review fulfilled by this supplier — excursions and transfer legs alike. */
    ReviewStats statsForSupplier(UUID supplierId);

    /** Aggregate over every submitted transfer-leg review driven with this vehicle. */
    ReviewStats statsForVehicle(UUID vehicleId);

    /** The "Not Just Tours" score: aggregate of the platform rating on every submitted review. */
    ReviewStats websiteStats();

    /** Publicly visible reviews (consented + published + text cleared), newest first; {@code limit} capped. */
    List<PublishedReview> publishedReviews(int limit);

    /**
     * One page of an excursion's publicly visible reviews (the full gate: consented + published + text
     * cleared), newest first — the storefront detail page's review cards. Keyed by the excursion
     * <strong>slug</strong> frozen on the review at registration, so the storefront can ask with the
     * identity it already has.
     */
    /**
     * One page of the excursion's publicly visible reviews that carry a comment, newest first — the detail
     * page's cards. Ratings submitted without text are deliberately absent (they make no card) and
     * {@code total} counts written reviews only; {@link #statsForExcursion} is what counts every submission.
     */
    ExcursionReviewsPage publishedReviewsForExcursion(String excursionSlug, int page, int size);

    /**
     * Average rating per frozen review point over every <em>submitted</em> review of the excursion — the
     * storefront's breakdown bars ("Guide knowledge 4.8"). Follows the stats rule: consent and text
     * moderation gate display of a review, never its numbers. Points nobody has rated are absent.
     */
    List<PointAverage> pointBreakdownForExcursion(String excursionSlug);

    /** All of this customer's reviews — open ones to fill (with their frozen points) and sent ones — newest first. */
    List<MyReview> myReviews(UUID ownerId);

    /** The admin's moderation queue: submitted reviews whose text waits for a verdict, oldest first; capped. */
    List<ModerationItem> moderationInbox(int limit);

    /**
     * One page of the admin's ledger under {@code filter}, newest first — nothing masked, seeded rows
     * flagged. Paged at the database: a seeded batch is hundreds of rows and each carries two JSON
     * columns, so the ledger never loads what the page does not show.
     */
    Page<AdminReviewItem> adminLedger(AdminLedgerFilter filter, int page, int size);

    /**
     * The ledger's counters over the filter's <em>subject window</em> (excursion and dates) — the lens
     * fields are ignored on purpose: these numbers say how many rows each lens would show.
     */
    AdminLedgerCounts adminLedgerCounts(AdminLedgerFilter filter);

    /** {@code average} is null when {@code count} is 0. */
    record ReviewStats(long count, Double average) {
    }

    /** A review cleared for public display. {@code ownerId} lets the web layer resolve the display name. */
    record PublishedReview(UUID id, ReviewedService serviceKind, UUID serviceId, int overallRating,
            String comment, int platformRating, String websiteComment, UUID ownerId, Instant submittedAt) {
    }

    /** One page of an excursion's publicly visible reviews, newest first, plus the gated total. */
    record ExcursionReviewsPage(List<ExcursionReviewCard> items, long total, int page, int size) {
    }

    /**
     * One public review card — no owner id on a public read. {@code authorName} is the shortened
     * "Marie L." where the customer chose to show their name at submit — null otherwise (the storefront
     * renders its Anonymous placeholder).
     */
    record ExcursionReviewCard(UUID id, int overallRating, String comment, String authorName,
            Instant submittedAt) {
    }

    /**
     * One review point's aggregate over an excursion's submitted reviews. Label/icon come from the
     * newest frozen snapshot, so a later catalog rename shows its current wording.
     */
    record PointAverage(UUID pointId, String slug, Translated<String> label, String iconKey,
            double average, long count) {
    }

    /** The customer's own view — everything they need to fill an open review or re-read a sent one. */
    record MyReview(UUID id, String bookingReference, int legIndex, ReviewedService serviceKind, UUID serviceId,
            boolean submitted, Set<UUID> reviewPointIds, List<MyReviewPoint> points,
            Map<UUID, Integer> pointRatings, Integer overallRating,
            String comment, Integer platformRating, String websiteComment, boolean consentToPublish,
            boolean showName, Instant createdAt, Instant submittedAt) {
    }

    /** One frozen point as the customer must see it — the id to key the rating, label and icon to render. */
    record MyReviewPoint(UUID pointId, String slug, Translated<String> label, String iconKey) {
    }

    /** One entry of the moderation queue — the texts the admin has to judge. */
    record ModerationItem(UUID id, UUID ownerId, ReviewedService serviceKind, String comment,
            String websiteComment, Instant submittedAt) {
    }

    /**
     * One row of the admin's ledger — everything the moderation page decides over: the gates as they stand
     * ({@code textModeration} as the enum's name, null while nothing was submitted), the folded
     * {@code publiclyVisible} verdict, and the {@code adminSeeded} marker. {@code excursionSlug} only on
     * excursion reviews. {@code points} are the review's frozen points with their ratings — the ledger
     * shows the breakdown behind the overall star, not just the totals.
     */
    record AdminReviewItem(UUID id, String bookingReference, int legIndex, ReviewedService serviceKind,
            UUID serviceId, String excursionSlug, UUID ownerId, boolean adminSeeded, boolean submitted,
            Integer overallRating, Integer platformRating, String comment, String websiteComment,
            boolean consentToPublish, boolean showName, boolean adminPublished, String textModeration,
            String textLanguage, boolean publiclyVisible, Instant createdAt, Instant submittedAt,
            List<AdminReviewPoint> points) {
    }

    /** One frozen point on a ledger row — {@code rating} null while the review is still open (unrated). */
    record AdminReviewPoint(UUID pointId, String slug, Translated<String> label, String iconKey,
            Integer rating) {
    }

    /**
     * What the admin wants to see in the ledger — every field optional, null meaning "no narrowing".
     *
     * <p>Two of them are <em>lenses</em> (which rows): {@code seeded} true keeps only admin-seeded rows,
     * false only the ones customers wrote themselves; {@code pendingText} true keeps only rows whose free
     * text still waits for a verdict. The other two are the <em>subject window</em>:
     * {@code excursionId} narrows to one excursion — which also means excursion reviews only, since a
     * transfer leg has no excursion — and {@code from}/{@code to} are whole calendar days over the
     * review's creation, both inclusive.
     */
    record AdminLedgerFilter(Boolean seeded, Boolean pendingText, UUID excursionId, LocalDate from,
            LocalDate to) {

        /** The same window without the lenses — what the counters count over. */
        public AdminLedgerFilter subjectOnly() {
            return new AdminLedgerFilter(null, null, excursionId, from, to);
        }
    }

    /** How many rows each lens holds in the current subject window. {@code customer} is the rest. */
    record AdminLedgerCounts(long total, long seeded, long customer, long pendingText,
            long publiclyVisible) {
    }
}
