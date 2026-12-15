package com.example.demo.catalog.internal.application.live;

import com.example.demo.catalog.ExcursionBookingCountSource;
import com.example.demo.catalog.ExcursionRatingSource;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import com.example.demo.catalog.internal.domain.live.SocialProofCuration;
import com.example.demo.catalog.internal.domain.live.SocialProofCurationRepository;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Supplies the social-proof signals for an excursion's live projection — its booking counts and review stats,
 * each in a <strong>real</strong> (actual) and <strong>fake</strong> (curated / padded) flavour — that feed
 * {@link SocialProof}.
 *
 * <p>The real REVIEW figures come from the review module through the {@link ExcursionRatingSource} SPI and
 * the real BOOKING count from fulfilment through {@link ExcursionBookingCountSource} (both optional — zero
 * without an implementation, exactly like the seat ledger). The fake flavours come from the excursion's
 * {@link SocialProofCuration} row, all-zero when nobody curated — read fresh on every (re)compute, which is
 * what lets curated figures survive the projection row being re-minted.
 */
@Component
public class ExcursionSocialProofProvider {

    private final ObjectProvider<ExcursionRatingSource> ratings;
    private final ObjectProvider<ExcursionBookingCountSource> bookings;
    private final SocialProofCurationRepository curations;

    ExcursionSocialProofProvider(ObjectProvider<ExcursionRatingSource> ratings,
            ObjectProvider<ExcursionBookingCountSource> bookings, SocialProofCurationRepository curations) {
        this.ratings = ratings;
        this.bookings = bookings;
        this.curations = curations;
    }

    /** The excursion's real and fake booking counts. */
    public BookingCounts bookingCounts(UUID excursionId) {
        ExcursionBookingCountSource source = bookings.getIfAvailable();
        int real = source == null ? 0 : source.bookingCountFor(excursionId);
        int fake = curations.find(excursionId).map(SocialProofCuration::fakeBookingCount).orElse(0);
        return new BookingCounts(real, fake);
    }

    /** The excursion's real and fake review counts plus both average ratings. */
    public ReviewStats reviewStats(UUID excursionId) {
        SocialProofCuration curation = curations.find(excursionId).orElse(null);
        int fake = curation == null ? 0 : curation.fakeReviewCount();
        BigDecimal fakeAverage = curation == null ? null : curation.fakeAverageRating();

        ExcursionRatingSource source = ratings.getIfAvailable();
        if (source == null) {
            return new ReviewStats(0, fake, null, fakeAverage);
        }
        ExcursionRatingSource.Rating rating = source.ratingFor(excursionId);
        return new ReviewStats(rating.count(), fake, rating.average(), fakeAverage);
    }

    /** Real (actual) and fake (curated) booking counts for an excursion. */
    public record BookingCounts(int real, int fake) {
    }

    /** Real and fake review counts plus both averages (null where unrated / uncurated). */
    public record ReviewStats(int real, int fake, BigDecimal realAverage, BigDecimal fakeAverage) {
    }
}
