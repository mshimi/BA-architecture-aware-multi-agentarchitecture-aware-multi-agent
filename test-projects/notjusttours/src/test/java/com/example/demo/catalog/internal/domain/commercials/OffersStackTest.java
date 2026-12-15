package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.eur;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.fixedPriceOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.minusPriceOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.percentageOffer;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@link Offers#bestOffer} under {@link OfferStrategy#STACK}: the fold applies every price-lowering offer in
 * band order (fixed → percentage → minus), reports the combined saving, and names the largest single
 * contributor — while APPLY_BEST keeps its one-winner behaviour on the same offers.
 */
class OffersStackTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate BOOKING = LocalDate.now();

    private Optional<AppliedOffer> resolve(OfferStrategy strategy, Offer... offers) {
        return new Offers(List.of(offers)).bestOffer(eur("100.00"), DEPARTURE, BOOKING, "08:00", strategy);
    }

    @Test
    void stackFoldsPercentageThenAmountOff() {
        Offer tenPercent = percentageOffer(10, DEPARTURE);
        Offer fiveOff = minusPriceOffer("5.00", DEPARTURE);
        AppliedOffer applied = resolve(OfferStrategy.STACK, fiveOff, tenPercent).orElseThrow();
        // 100 → 90 (10%) → 85 (−5): combined saving 15, largest contributor the percentage (10 > 5).
        assertThat(applied.saving()).isEqualTo(eur("15.00"));
        assertThat(applied.offerId()).isEqualTo(tenPercent.id());
        assertThat(applied.kind()).isEqualTo("PERCENTAGE_DISCOUNT");
    }

    @Test
    void stackRebasesOnTheFixedPriceFirst() {
        Offer eighty = fixedPriceOffer("80.00", DEPARTURE);
        Offer tenPercent = percentageOffer(10, DEPARTURE);
        AppliedOffer applied = resolve(OfferStrategy.STACK, tenPercent, eighty).orElseThrow();
        // 100 → 80 (fixed, first band) → 72 (10%): saving 28, largest contributor the fixed price (20 > 8).
        assertThat(applied.saving()).isEqualTo(eur("28.00"));
        assertThat(applied.offerId()).isEqualTo(eighty.id());
    }

    @Test
    void stackSkipsOffersThatDoNotLowerTheRunningPrice() {
        Offer raiseTo120 = fixedPriceOffer("120.00", DEPARTURE);
        Offer tenPercent = percentageOffer(10, DEPARTURE);
        AppliedOffer applied = resolve(OfferStrategy.STACK, raiseTo120, tenPercent).orElseThrow();
        assertThat(applied.saving()).isEqualTo(eur("10.00"));
        assertThat(applied.offerId()).isEqualTo(tenPercent.id());
    }

    @Test
    void stackWithTwoFixedPricesEndsAtTheLowestWhateverTheOrder() {
        Offer thirty = fixedPriceOffer("30.00", DEPARTURE);
        Offer twentyFive = fixedPriceOffer("25.00", DEPARTURE);
        AppliedOffer applied = resolve(OfferStrategy.STACK, thirty, twentyFive).orElseThrow();
        assertThat(applied.saving()).isEqualTo(eur("75.00"));
        AppliedOffer reversed = resolve(OfferStrategy.STACK, twentyFive, thirty).orElseThrow();
        assertThat(reversed.saving()).isEqualTo(eur("75.00"));
    }

    @Test
    void stackIsEmptyWhenNothingLowersThePrice() {
        assertThat(resolve(OfferStrategy.STACK, fixedPriceOffer("150.00", DEPARTURE))).isEmpty();
        assertThat(resolve(OfferStrategy.STACK)).isEmpty();
    }

    @Test
    void applyBestStillPicksTheSingleLowestFinalPrice() {
        Offer tenPercent = percentageOffer(10, DEPARTURE);
        Offer twentyOff = minusPriceOffer("20.00", DEPARTURE);
        AppliedOffer applied = resolve(OfferStrategy.APPLY_BEST, tenPercent, twentyOff).orElseThrow();
        assertThat(applied.saving()).isEqualTo(eur("20.00"));
        assertThat(applied.offerId()).isEqualTo(twentyOff.id());
    }

    @Test
    void noneAppliesNothing() {
        assertThat(resolve(OfferStrategy.NONE, percentageOffer(10, DEPARTURE))).isEmpty();
    }
}
