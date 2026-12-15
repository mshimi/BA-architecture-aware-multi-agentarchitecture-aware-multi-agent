package com.example.demo.review.internal.queries;

import com.example.demo.review.internal.domain.Review;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only Spring Data repository behind {@link ReviewQueriesHandler}. Package-private; aggregates via
 * JPQL over the subtype entities ({@code avg} returns {@code null} on no rows), lists as bounded entity
 * loads mapped to views in the handler — a review row is small, and every list here is capped or
 * owner-scoped. The admin ledger is the one read whose filters vary per call, so it comes through
 * {@link JpaSpecificationExecutor} instead of a fixed query.
 */
interface ReviewReadRepository extends Repository<Review, UUID>, JpaSpecificationExecutor<Review> {

    // ── stats (submitted only — consent/moderation never gate the numbers) ────────

    @Query("select count(r) from ExcursionReview r where r.status = :status and r.excursionId = :excursionId")
    long countSubmittedForExcursion(@Param("status") Review.Status status, @Param("excursionId") UUID excursionId);

    @Query("select avg(r.overallRating) from ExcursionReview r where r.status = :status"
            + " and r.excursionId = :excursionId")
    Double averageOverallForExcursion(@Param("status") Review.Status status, @Param("excursionId") UUID excursionId);

    long countByStatusAndSupplierId(Review.Status status, UUID supplierId);

    @Query("select avg(r.overallRating) from Review r where r.status = :status and r.supplierId = :supplierId")
    Double averageOverallForSupplier(@Param("status") Review.Status status, @Param("supplierId") UUID supplierId);

    @Query("select count(r) from TransferReview r where r.status = :status and r.vehicleId = :vehicleId")
    long countSubmittedForVehicle(@Param("status") Review.Status status, @Param("vehicleId") UUID vehicleId);

    @Query("select avg(r.overallRating) from TransferReview r where r.status = :status and r.vehicleId = :vehicleId")
    Double averageOverallForVehicle(@Param("status") Review.Status status, @Param("vehicleId") UUID vehicleId);

    long countByStatus(Review.Status status);

    @Query("select avg(r.platformRating) from Review r where r.status = :status")
    Double averagePlatform(@Param("status") Review.Status status);

    // ── lists ────────────────────────────────────────────────────────────────────

    @Query("select r from Review r where r.status = :status and r.consentToPublish = true"
            + " and r.adminPublished = true and r.textModeration in :clearedText order by r.submittedAt desc")
    List<Review> findPublished(@Param("status") Review.Status status,
            @Param("clearedText") Collection<Review.TextModeration> clearedText, Pageable page);

    /**
     * The excursion's publicly visible reviews that actually SAY something — the detail page's cards.
     *
     * <p>The blank-comment filter is here, in the query, rather than in the caller: a rating with no text
     * makes no card (it would be a name, a date and five stars with nothing to read), so shipping those rows
     * to the storefront only to drop them means paging past silent ratings to find the written ones —
     * an excursion with 261 ratings and no comments answered with 100 useless rows before this line existed.
     * Silent ratings still count everywhere it matters: {@code statsForExcursion} and the point breakdown
     * aggregate every submission.
     */
    @Query("select r from ExcursionReview r where r.status = :status and r.consentToPublish = true"
            + " and r.adminPublished = true and r.textModeration in :clearedText and r.excursionSlug = :slug"
            + " and r.comment is not null and length(trim(r.comment)) > 0"
            + " order by r.submittedAt desc")
    List<Review> findWrittenForExcursion(@Param("status") Review.Status status,
            @Param("clearedText") Collection<Review.TextModeration> clearedText, @Param("slug") String slug,
            Pageable page);

    /** How many written reviews the excursion has — the total the cards page reports (see above). */
    @Query("select count(r) from ExcursionReview r where r.status = :status and r.consentToPublish = true"
            + " and r.adminPublished = true and r.textModeration in :clearedText and r.excursionSlug = :slug"
            + " and r.comment is not null and length(trim(r.comment)) > 0")
    long countWrittenForExcursion(@Param("status") Review.Status status,
            @Param("clearedText") Collection<Review.TextModeration> clearedText, @Param("slug") String slug);

    /** Newest submitted reviews of the excursion (any consent/moderation) — the breakdown fold's sample. */
    @Query("select r from ExcursionReview r where r.status = :status and r.excursionSlug = :slug"
            + " order by r.submittedAt desc")
    List<Review> findSubmittedForExcursion(@Param("status") Review.Status status, @Param("slug") String slug,
            Pageable page);

    List<Review> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    @Query("select r from Review r where r.textModeration = :pending order by r.submittedAt asc")
    List<Review> findModerationQueue(@Param("pending") Review.TextModeration pending, Pageable page);

    // ── the admin ledger (filters arrive as a specification, paging as the pageable) ──

    Page<Review> findAll(Specification<Review> spec, Pageable pageable);

    long count(Specification<Review> spec);
}
