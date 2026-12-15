package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.bracket;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.commercials;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.config;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.eur;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.groupRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.percentageOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.stopSale;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ExcursionCommercials#priceDeparture} — the commercials-side pricing resolution for a
 * single booking (schedule / rule / offer ids, seats, per-unit NET). Pure in-memory aggregate — no Spring / DB.
 */
class ExcursionCommercialsPriceDepartureTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate BOOKING = LocalDate.now();
    private static final Party TWO_ADULTS = new Party(2, List.of());

    private static BookingRequest request(Party party) {
        return new BookingRequest(DEPARTURE, BOOKING, "09:00", party, null);
    }

    @Test
    void sharedResolvesThePerAdultNetAndIds() {
        PriceRule rule = perPersonRule("50.00", DEPARTURE);
        var schedule = dailySchedule(20, "09:00");
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(rule), List.of(schedule), List.of(), List.of(), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.adultNet()).isEqualTo(eur("50.00")); // per adult, not × pax
        assertThat(pricing.groupNet()).isNull();
        assertThat(pricing.scheduleId()).isEqualTo(schedule.id());
        assertThat(pricing.priceRuleId()).isEqualTo(rule.id());
        assertThat(pricing.seats()).isEqualTo(20);
        assertThat(pricing.currency()).isEqualTo(Currency.EUR);
        assertThat(pricing.offerId()).isNull();
        assertThat(pricing.offerSaving()).isNull();
    }

    @Test
    void privateResolvesTheGroupFlatNet() {
        DeparturePricing pricing = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(DEPARTURE, bracket(1, 4, "200.00"))), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30))
                .priceDeparture(request(new Party(3, List.of())), TestTime.NOW).orElseThrow();

        assertThat(pricing.groupNet()).isEqualTo(eur("200.00")); // whole-group flat (1–4 bracket)
        assertThat(pricing.adultNet()).isNull();
    }

    @Test
    void privateAddsThePerHeadRateToTheBracketBasePrice() {
        DeparturePricing pricing = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(DEPARTURE, bracket(1, 4, "150.00", "40.00"))), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30))
                .priceDeparture(request(new Party(3, List.of())), TestTime.NOW).orElseThrow();

        assertThat(pricing.groupNet()).isEqualTo(eur("270.00")); // 150 basePrice + 40 × 3 pax
        assertThat(pricing.adultNet()).isNull();
    }

    @Test
    void emptyWhenStopSaled() {
        assertThat(commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(stopSale(DEPARTURE, DEPARTURE, "09:00")), List.of(), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW)).isEmpty();
    }

    @Test
    void emptyWhenWithinTheBookingLead() {
        BookingRequest soon = new BookingRequest(LocalDate.now().plusDays(1), BOOKING, "09:00", TWO_ADULTS, null);
        assertThat(commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", LocalDate.now())), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .priceDeparture(soon, TestTime.NOW)).isEmpty();
    }

    @Test
    void emptyWhenNoRuleMatches() {
        assertThat(commercials(excursion(ExcursionType.SHARED),
                List.of(), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW)).isEmpty();
    }

    @Test
    void emptyWhenTheStartTimeIsMalformed() {
        BookingRequest bad = new BookingRequest(DEPARTURE, BOOKING, "99:99", TWO_ADULTS, null);
        assertThat(commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .priceDeparture(bad, TestTime.NOW)).isEmpty();
    }

    @Test
    void emptyWhenTheSlotIsNotProduced() {
        BookingRequest other = new BookingRequest(DEPARTURE, BOOKING, "10:00", TWO_ADULTS, null);
        assertThat(commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .priceDeparture(other, TestTime.NOW)).isEmpty();
    }

    @Test
    void offerIsResolvedButNotSubtractedFromNet() {
        Offer offer = percentageOffer(10, DEPARTURE);
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(offer), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.offerId()).isEqualTo(offer.id());
        assertThat(pricing.offerSaving()).isEqualTo(eur("10.00")); // 10% of the 100.00 party base
        assertThat(pricing.adultNet()).isEqualTo(eur("50.00"));    // NET unchanged
    }

    @Test
    void offerStrategyNoneCarriesNoOffer() {
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(10, DEPARTURE)),
                config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.NONE, 1, 30))
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.offerId()).isNull();
        assertThat(pricing.offerSaving()).isNull();
    }

    @Test
    void theBestOfSeveralOffersWins() {
        Offer small = percentageOffer(10, DEPARTURE);
        Offer big = percentageOffer(25, DEPARTURE);
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(small, big), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.offerId()).isEqualTo(big.id());
        assertThat(pricing.offerSaving()).isEqualTo(eur("25.00")); // 25% of 100.00
    }

    @Test
    void anOfferThatDoesNotLowerThePriceIsIgnored() {
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(0, DEPARTURE)), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.offerId()).isNull();
    }

    @Test
    void cheapestFirstPicksTheCheaperRule() {
        PriceRule pricey = perPersonRule("60.00", DEPARTURE);
        PriceRule cheap = perPersonRule("40.00", DEPARTURE);
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(pricey, cheap), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.priceRuleId()).isEqualTo(cheap.id());
        assertThat(pricing.adultNet()).isEqualTo(eur("40.00"));
    }

    @Test
    void seatsSumAcrossSchedules() {
        DeparturePricing pricing = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)),
                List.of(dailySchedule(20, "09:00"), dailySchedule(15, "09:00")), List.of(), List.of(), defaults())
                .priceDeparture(request(TWO_ADULTS), TestTime.NOW).orElseThrow();

        assertThat(pricing.seats()).isEqualTo(35);
    }
}
