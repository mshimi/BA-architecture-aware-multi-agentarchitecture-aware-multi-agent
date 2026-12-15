package com.example.demo.catalog.internal.application.live;

import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.live.FromPrice;
import com.example.demo.catalog.internal.domain.live.LiveExcursion;
import com.example.demo.catalog.internal.domain.live.SocialProof;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Assembles a fresh {@link LiveExcursion} projection row one way: the card fields (slug / type / transfer
 * requirement) come from the loaded {@link ExcursionCommercials}, the from-price is passed in (resolved by
 * {@link LiveFromPriceResolver}), and the social proof from {@link ExcursionSocialProofProvider}. Shared by the
 * live use cases so a row is built identically wherever it is minted.
 */
@Component
public class LiveExcursionFactory {

    private final ExcursionSocialProofProvider socialProof;

    public LiveExcursionFactory(ExcursionSocialProofProvider socialProof) {
        this.socialProof = socialProof;
    }

    /**
     * A fresh (unsaved) LIVE row for the excursion at the given from-price ({@code null} when unpriced) and its
     * sellable dates over the horizon (empty when nothing is currently sellable).
     */
    public LiveExcursion create(ExcursionCommercials commercial, FromPrice fromPrice, BigDecimal fromPriceBaseAmount,
            List<String> sellableDates) {
        UUID excursionId = commercial.excursionId();
        return LiveExcursion.create(excursionId, commercial.slug(), commercial.type(),
                commercial.transferRequirement(), commercial.confirmationMode(), fromPrice, fromPriceBaseAmount,
                sellableDates, socialProofFor(excursionId));
    }

    /**
     * The row's social proof from the provider — real figures from the module SPIs, fake (curated) ones
     * from the curation store, each landing only in its own column so the display rule reads them honestly.
     * Public: the recompute refreshes an EXISTING row's figures through this too, so they never freeze at
     * mint time — which is exactly how a curated figure survives the row being re-minted.
     */
    public SocialProof socialProofFor(UUID excursionId) {
        var bookings = socialProof.bookingCounts(excursionId);
        var reviews = socialProof.reviewStats(excursionId);
        return new SocialProof(bookings.fake(), bookings.real(), reviews.fake(), reviews.real(),
                reviews.fakeAverage(), reviews.realAverage());
    }
}
