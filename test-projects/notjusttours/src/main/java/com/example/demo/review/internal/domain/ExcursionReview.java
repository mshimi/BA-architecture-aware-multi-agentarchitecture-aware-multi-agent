package com.example.demo.review.internal.domain;

import com.example.demo.review.ReviewedService;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A review of one completed excursion booking ({@code EXCURSION} discriminator) — the booking as a whole
 * is the subject, so it always uses {@link Review#EXCURSION_LEG leg 0}. Carries the reviewed excursion's
 * identity as loose references frozen at registration: the {@code excursionId} and {@code excursionSlug}
 * (from the booking's own frozen ref — stable even if catalog re-slugs), and the {@code liveExcursionId}
 * of the LIVE storefront row at completion time ({@code null} when the excursion was off sale by then) —
 * so storefront aggregation can join on whichever identity it has at hand.
 */
@Entity
@DiscriminatorValue("EXCURSION")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExcursionReview extends Review {

    @Column(name = "excursion_id")
    private UUID excursionId;

    @Column(name = "excursion_slug")
    private String excursionSlug;

    /** The LIVE storefront row at completion time — {@code null} when the excursion was off sale. */
    @Column(name = "live_excursion_id")
    private UUID liveExcursionId;

    private ExcursionReview(UUID id, String bookingReference, UUID ownerId, UUID excursionId,
            String excursionSlug, UUID liveExcursionId, UUID supplierId, List<ReviewPointSnapshot> points) {
        super(id, bookingReference, EXCURSION_LEG, ownerId, supplierId, points);
        this.excursionId = Objects.requireNonNull(excursionId, "excursionId");
        this.excursionSlug = excursionSlug;
        this.liveExcursionId = liveExcursionId;
    }

    /** Open the review waiting for the customer — the lazy registration path. */
    public static ExcursionReview open(String bookingReference, UUID ownerId, UUID excursionId,
            String excursionSlug, UUID liveExcursionId, UUID supplierId, List<ReviewPointSnapshot> points) {
        return new ExcursionReview(UUID.randomUUID(), bookingReference, ownerId, excursionId, excursionSlug,
                liveExcursionId, supplierId, points);
    }

    /**
     * An admin-seeded review — born submitted and published, marked {@code adminSeeded} so it can be swept
     * away in bulk. {@code bookingReference} is a synthetic {@code SEED-…} value (the unique
     * {@code (reference, leg)} pair still holds); the acting admin stands as the owner, so the row says who
     * made it even before the flag is read.
     */
    public static ExcursionReview seed(String bookingReference, UUID adminId, UUID excursionId,
            String excursionSlug, UUID liveExcursionId, UUID supplierId, List<ReviewPointSnapshot> points,
            java.util.Map<UUID, Integer> pointRatings, int overallRating, int platformRating,
            java.time.Instant at) {
        ExcursionReview review = open(bookingReference, adminId, excursionId, excursionSlug,
                liveExcursionId, supplierId, points);
        review.seedAsSubmitted(pointRatings, overallRating, platformRating, at);
        return review;
    }

    @Override
    public ReviewedService serviceKind() {
        return ReviewedService.EXCURSION;
    }

    @Override
    public UUID serviceId() {
        return excursionId;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public String excursionSlug() {
        return excursionSlug;
    }

    public UUID liveExcursionId() {
        return liveExcursionId;
    }
}