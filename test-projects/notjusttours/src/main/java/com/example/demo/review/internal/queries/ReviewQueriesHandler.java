package com.example.demo.review.internal.queries;

import com.example.demo.review.ReviewQueries;
import com.example.demo.review.ReviewedService;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.Review.Status;
import com.example.demo.review.internal.domain.Review.TextModeration;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.web.PageClamp;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/**
 * Read-side handler implementing {@link ReviewQueries}. Stats aggregate every submitted review; only the
 * published reads apply the full visibility gate. List limits are capped at {@value #MAX_PAGE} (CC-3: no
 * caller-controlled unbounded reads); the per-point breakdown folds the newest
 * {@value #BREAKDOWN_SAMPLE} submitted reviews in memory — the point ratings live in one JSON column per
 * row, so SQL can't aggregate them, and a bounded newest-first sample keeps the read cheap while staying
 * representative.
 */
@Queries
class ReviewQueriesHandler implements ReviewQueries {

    private static final int MAX_PAGE = 100;
    /**
     * The excursion cards are testimonials, not an archive: the detail page shows three and offers the rest
     * behind one link, so a page beyond this serves nobody and costs a directory read per consenting row.
     */
    private static final int MAX_EXCURSION_CARDS = 24;
    private static final int BREAKDOWN_SAMPLE = 500;
    private static final Set<TextModeration> CLEARED_TEXT = Set.of(TextModeration.NOT_NEEDED, TextModeration.APPROVED);

    private final ReviewReadRepository repository;
    private final com.example.demo.review.internal.external.IamGateway iam;

    ReviewQueriesHandler(ReviewReadRepository repository,
            com.example.demo.review.internal.external.IamGateway iam) {
        this.repository = repository;
        this.iam = iam;
    }

    @Override
    public ReviewStats statsForExcursion(UUID excursionId) {
        return new ReviewStats(
                repository.countSubmittedForExcursion(Status.SUBMITTED, excursionId),
                repository.averageOverallForExcursion(Status.SUBMITTED, excursionId));
    }

    @Override
    public ReviewStats statsForSupplier(UUID supplierId) {
        return new ReviewStats(
                repository.countByStatusAndSupplierId(Status.SUBMITTED, supplierId),
                repository.averageOverallForSupplier(Status.SUBMITTED, supplierId));
    }

    @Override
    public ReviewStats statsForVehicle(UUID vehicleId) {
        return new ReviewStats(
                repository.countSubmittedForVehicle(Status.SUBMITTED, vehicleId),
                repository.averageOverallForVehicle(Status.SUBMITTED, vehicleId));
    }

    @Override
    public ReviewStats websiteStats() {
        return new ReviewStats(
                repository.countByStatus(Status.SUBMITTED),
                repository.averagePlatform(Status.SUBMITTED));
    }

    @Override
    public List<PublishedReview> publishedReviews(int limit) {
        // text needs no re-filtering here: NOT_NEEDED rows have no text by definition, APPROVED text may show
        return repository.findPublished(Status.SUBMITTED, CLEARED_TEXT, page(limit)).stream()
                .map(r -> new PublishedReview(r.id(), r.serviceKind(), r.serviceId(), r.overallRating(),
                        r.comment(), r.platformRating(), r.websiteComment(), r.ownerId(), r.submittedAt()))
                .toList();
    }

    @Override
    public ExcursionReviewsPage publishedReviewsForExcursion(String excursionSlug, int page, int size) {
        int cappedSize = Math.min(Math.max(size, 1), MAX_EXCURSION_CARDS);
        int safePage = Math.max(page, 0);
        List<ExcursionReviewCard> items = repository
                .findWrittenForExcursion(Status.SUBMITTED, CLEARED_TEXT, excursionSlug,
                        PageRequest.of(safePage, cappedSize))
                .stream()
                // The name only with the customer's consent — one directory read per consenting row on a
                // page of at most MAX_EXCURSION_CARDS cards, behind the frontend's own revalidate window.
                .map(r -> new ExcursionReviewCard(r.id(), r.overallRating(), r.comment(),
                        r.showName() ? iam.publicAuthorName(r.ownerId()) : null, r.submittedAt()))
                .toList();
        // WRITTEN reviews, matching the rows above: the number the storefront's "show all" link promises is
        // the number that link opens. The count of EVERY submission is statsForExcursion's answer, not this.
        long total = repository.countWrittenForExcursion(Status.SUBMITTED, CLEARED_TEXT, excursionSlug);
        return new ExcursionReviewsPage(items, total, safePage, cappedSize);
    }

    @Override
    public List<PointAverage> pointBreakdownForExcursion(String excursionSlug) {
        List<Review> sample = repository.findSubmittedForExcursion(Status.SUBMITTED, excursionSlug,
                PageRequest.of(0, BREAKDOWN_SAMPLE));
        // Fold per point: sum + count, keeping the first (= newest) snapshot's wording for the label.
        Map<UUID, PointFold> byPoint = new LinkedHashMap<>();
        for (Review review : sample) {
            Map<UUID, Integer> ratings = review.pointRatings();
            for (ReviewPointSnapshot point : review.reviewPoints()) {
                Integer rating = ratings.get(point.pointId());
                if (rating == null) {
                    continue;
                }
                byPoint.computeIfAbsent(point.pointId(), unused -> new PointFold(point)).add(rating);
            }
        }
        return byPoint.values().stream()
                .map(fold -> new PointAverage(fold.snapshot.pointId(), fold.snapshot.slug(),
                        fold.snapshot.label(), fold.snapshot.iconKey(),
                        Math.round(fold.sum * 10.0 / fold.count) / 10.0, fold.count))
                .toList();
    }

    /** Mutable per-point accumulator for the breakdown fold. */
    private static final class PointFold {

        private final ReviewPointSnapshot snapshot;
        private long sum;
        private long count;

        private PointFold(ReviewPointSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        private void add(int rating) {
            sum += rating;
            count++;
        }
    }

    @Override
    public List<MyReview> myReviews(UUID ownerId) {
        return repository.findByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .map(ReviewQueriesHandler::toMyReview)
                .toList();
    }

    /** One review as its owner sees it — the frozen points travel with their labels, ready to render. */
    private static MyReview toMyReview(Review r) {
        List<MyReviewPoint> points = r.reviewPoints().stream()
                .map(p -> new MyReviewPoint(p.pointId(), p.slug(), p.label(), p.iconKey()))
                .toList();
        return new MyReview(r.id(), r.bookingReference(), r.legIndex(), r.serviceKind(),
                r.serviceId(), r.status() == Status.SUBMITTED, r.reviewPointIds(), points, r.pointRatings(),
                r.overallRating(), r.comment(), r.platformRating(), r.websiteComment(),
                r.consentToPublish(), r.showName(), r.createdAt(), r.submittedAt());
    }

    @Override
    public List<ModerationItem> moderationInbox(int limit) {
        return repository.findModerationQueue(TextModeration.PENDING, page(limit)).stream()
                .map(r -> new ModerationItem(r.id(), r.ownerId(), r.serviceKind(), r.comment(),
                        r.websiteComment(), r.submittedAt()))
                .toList();
    }

    @Override
    public Page<AdminReviewItem> adminLedger(AdminLedgerFilter filter, int page, int size) {
        int safePage = PageClamp.page(page);
        int safeSize = PageClamp.size(size);
        // createdAt then id: seeded batches share back-dated timestamps, and a tie the database breaks
        // differently per query would show the same row on two pages and drop another entirely.
        org.springframework.data.domain.Page<Review> found = repository.findAll(ledger(filter),
                PageRequest.of(safePage, safeSize,
                        Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new Page<>(found.getContent().stream().map(ReviewQueriesHandler::toAdminItem).toList(),
                safePage, safeSize, found.getTotalElements());
    }

    @Override
    public AdminLedgerCounts adminLedgerCounts(AdminLedgerFilter filter) {
        AdminLedgerFilter window = filter.subjectOnly();
        long total = repository.count(ledger(window));
        long seeded = repository.count(ledger(new AdminLedgerFilter(true, null,
                window.excursionId(), window.from(), window.to())));
        long pendingText = repository.count(ledger(new AdminLedgerFilter(null, true,
                window.excursionId(), window.from(), window.to())));
        long publiclyVisible = repository.count(ledger(window).and(ReviewQueriesHandler::visibleToThePublic));
        return new AdminLedgerCounts(total, seeded, total - seeded, pendingText, publiclyVisible);
    }

    /** The ledger's filters as one specification — every null field simply adds no predicate. */
    private static Specification<Review> ledger(AdminLedgerFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (filter.seeded() != null) {
                where.add(filter.seeded()
                        ? cb.isTrue(root.get("adminSeeded"))
                        // adminSeeded is a nullable Boolean (ddl-auto could not backfill it): a
                        // customer's row reads null on the old rows and false on the new ones alike.
                        : cb.or(cb.isNull(root.get("adminSeeded")), cb.isFalse(root.get("adminSeeded"))));
            }
            if (Boolean.TRUE.equals(filter.pendingText())) {
                where.add(cb.equal(root.get("textModeration"), TextModeration.PENDING));
            }
            if (filter.excursionId() != null) {
                // excursionId lives on the ExcursionReview subtype (one discriminated table), so asking
                // for an excursion also says "excursion reviews only" — which is what was meant.
                where.add(cb.equal(root.type(), ExcursionReview.class));
                where.add(cb.equal(cb.treat(root, ExcursionReview.class).get("excursionId"),
                        filter.excursionId()));
            }
            // The filter's dates are calendar days, the column an instant: floor at UTC midnight and take
            // the day after as the exclusive ceiling, the same convention the admin booking search uses.
            if (filter.from() != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("createdAt"),
                        filter.from().atStartOfDay().toInstant(ZoneOffset.UTC)));
            }
            if (filter.to() != null) {
                where.add(cb.lessThan(root.get("createdAt"),
                        filter.to().plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    /** {@code Review.isPubliclyVisible()} as a predicate — all four gates, folded the same way. */
    private static Predicate visibleToThePublic(Root<Review> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        return cb.and(
                cb.equal(root.get("status"), Status.SUBMITTED),
                cb.isTrue(root.get("consentToPublish")),
                cb.isTrue(root.get("adminPublished")),
                root.get("textModeration").in(CLEARED_TEXT));
    }

    private static AdminReviewItem toAdminItem(Review r) {
        return new AdminReviewItem(r.id(), r.bookingReference(), r.legIndex(), r.serviceKind(),
                r.serviceId(), r instanceof ExcursionReview e ? e.excursionSlug() : null,
                r.ownerId(), r.isAdminSeeded(), r.status() == Status.SUBMITTED,
                r.overallRating(), r.platformRating(), r.comment(), r.websiteComment(),
                r.consentToPublish(), r.showName(), r.adminPublished(),
                r.textModeration() == null ? null : r.textModeration().name(),
                r.textLanguage() == null ? null : r.textLanguage().code(), r.isPubliclyVisible(),
                r.createdAt(), r.submittedAt(), adminPoints(r));
    }

    /** The frozen points in snapshot order, each with its rating — null on a point not (yet) rated. */
    private static List<AdminReviewPoint> adminPoints(Review r) {
        Map<UUID, Integer> ratings = r.pointRatings();
        return r.reviewPoints().stream()
                .map(p -> new AdminReviewPoint(p.pointId(), p.slug(), p.label(), p.iconKey(),
                        ratings.get(p.pointId())))
                .toList();
    }

    private static Pageable page(int limit) {
        return PageRequest.of(0, Math.min(Math.max(limit, 1), MAX_PAGE));
    }
}
