package com.example.demo.catalog.internal.domain.live;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The curated (fake) social-proof figures an admin set for one excursion — the durable source the live
 * projection re-reads on every recompute. Keyed by the excursion id, NOT stored on {@link LiveExcursion}:
 * a recompute re-mints that row, so figures living only there were lost on the next price change — the
 * motivating bug behind this table.
 *
 * <p>The curated figures are a display floor, not a lie about the real ones: {@link SocialProof} keeps
 * both flavours side by side, the real columns stay auditable, and the display rules decide what shows.
 */
@Entity
@Table(name = "excursion_social_proof_curation")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SocialProofCuration {

    @Id
    @Column(name = "excursion_id")
    private UUID excursionId;

    @Column(name = "fake_booking_count", nullable = false)
    private int fakeBookingCount;

    @Column(name = "fake_review_count", nullable = false)
    private int fakeReviewCount;

    /** Null means no curated rating — the card shows the real one or nothing. */
    @Column(name = "fake_average_rating")
    private BigDecimal fakeAverageRating;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** The admin who last set the figures — fudged numbers deserve a name next to them. */
    @Column(name = "updated_by")
    private UUID updatedBy;

    private SocialProofCuration(UUID excursionId) {
        this.excursionId = excursionId;
    }

    /** A fresh curation row for the excursion; call {@link #curate} to give it figures. */
    public static SocialProofCuration forExcursion(UUID excursionId) {
        return new SocialProofCuration(excursionId);
    }

    /** Set the curated figures. Counts must be ≥ 0; the rating, when given, must read like one (0–5). */
    public void curate(int fakeBookingCount, int fakeReviewCount, BigDecimal fakeAverageRating,
            UUID updatedBy, Instant at) {
        if (fakeBookingCount < 0 || fakeReviewCount < 0) {
            throw new IllegalArgumentException("curated counts cannot be negative");
        }
        if (fakeAverageRating != null
                && (fakeAverageRating.signum() < 0 || fakeAverageRating.compareTo(BigDecimal.valueOf(5)) > 0)) {
            throw new IllegalArgumentException("curated average rating must be between 0 and 5");
        }
        this.fakeBookingCount = fakeBookingCount;
        this.fakeReviewCount = fakeReviewCount;
        this.fakeAverageRating = fakeAverageRating;
        this.updatedBy = updatedBy;
        this.updatedAt = at;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public int fakeBookingCount() {
        return fakeBookingCount;
    }

    public int fakeReviewCount() {
        return fakeReviewCount;
    }

    public BigDecimal fakeAverageRating() {
        return fakeAverageRating;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public UUID updatedBy() {
        return updatedBy;
    }
}
