package com.example.demo.catalog.internal.domain.live;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The social-proof signals shown on a {@link LiveExcursion}'s storefront card — a value object.
 *
 * <p>Bundles three trust metrics — how many times the excursion has been booked, how many reviews it has, and
 * its average rating — each in two flavours: a <strong>fake</strong> (curated) figure an admin sets through
 * the curation store ({@code SocialProofCuration}), and the <strong>real</strong> figure fed by fulfilment
 * ({@code ExcursionBookingCountSource}) and the review module ({@code ExcursionRatingSource}). Keeping both
 * lets the display value be curated while the true value stays auditable: bookings display and sort by
 * fake + real (padding is a floor the earned count grows on), reviews by the takeover rule
 * ({@code LiveExcursionRow.displayReviewCount} — real once a complete real aggregate exists).
 */
@Embeddable
public record SocialProof(
        int fakeBookingCount,
        int realBookingCount,
        int fakeReviewCount,
        int realReviewCount,
        BigDecimal fakeAverageRating,
        BigDecimal realAverageRating)
        implements Serializable {

    private static final int RATING_SCALE = 2;

    public SocialProof {
        fakeAverageRating = normalizeRating(fakeAverageRating);
        realAverageRating = normalizeRating(realAverageRating);
    }

    private static BigDecimal normalizeRating(BigDecimal rating) {
        return rating == null ? null : rating.setScale(RATING_SCALE, RoundingMode.HALF_UP);
    }

    /** No social proof yet — all counts zero, ratings absent. */
    public static SocialProof none() {
        return new SocialProof(0, 0, 0, 0, null, null);
    }
}