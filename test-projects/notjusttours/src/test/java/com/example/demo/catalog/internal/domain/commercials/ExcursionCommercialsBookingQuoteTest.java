package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.bracket;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.commercials;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.config;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.eur;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.fixedPriceOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.groupRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.minusPriceOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.stopSale;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link ExcursionCommercials#bookingQuote} — the happy paths, and that each unbookable / unpriceable
 * departure throws its specific {@link BookingQuotationException} reason (rather than the silent empty of
 * {@code priceDeparture}). Pure in-memory aggregate — no Spring / DB.
 */
class ExcursionCommercialsBookingQuoteTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30); // clears the 7-day booking lead
    private static final LocalDate BOOKING = LocalDate.now();

    private static BookingRequest request(LocalDate date, String startTime, Party party) {
        return new BookingRequest(date, BOOKING, startTime, party, null);
    }

    @Test
    void sharedHappyPathReturnsAQuote() {
        BookingQuote quote = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(2, List.of())), TestTime.NOW);

        assertThat(quote.excursionType()).isEqualTo(ExcursionType.SHARED);
        assertThat(quote.adultNet()).isEqualTo(eur("50.00"));
        assertThat(quote.net()).isEqualTo(eur("100.00")); // 2 adults × 50
    }

    @Test
    void privateHappyPathReturnsAWholeGroupQuote() {
        BookingQuote quote = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(DEPARTURE, bracket(1, 4, "200.00"))), List.of(dailySchedule(8, "10:00")),
                List.of(), List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30))
                .bookingQuote(request(DEPARTURE, "10:00", new Party(3, List.of())), TestTime.NOW);

        assertThat(quote.adultNet()).isNull();
        assertThat(quote.net()).isEqualTo(eur("200.00")); // whole-group flat (1–4 bracket)
    }

    @Test
    void aFixedPriceOfferAppliesPerPersonNotPerParty() {
        // A FIXED_PRICE offer means "this price per fare unit". Resolved against the party net (as D1's first fix
        // did) it collapsed the whole party to one seat's price: 2 adults at unit 50 with a fixed price of 39 were
        // quoted a saving of 61 (net 100 → 39 total) instead of 22 (each adult 50 → 39).
        BookingQuote quote = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(fixedPriceOffer("39.00", DEPARTURE)), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(2, List.of())), TestTime.NOW);

        assertThat(quote.net()).isEqualTo(eur("100.00"));
        assertThat(quote.offerId()).isNotNull();
        assertThat(quote.offerSaving()).isEqualTo(eur("22.00")); // 2 × (50 − 39)
    }

    @Test
    void aMinusPriceOfferDiscountsEachFare() {
        BookingQuote quote = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(minusPriceOffer("5.00", DEPARTURE)), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(3, List.of())), TestTime.NOW);

        assertThat(quote.net()).isEqualTo(eur("150.00"));
        assertThat(quote.offerSaving()).isEqualTo(eur("15.00")); // 5 off each of the 3 fares
    }

    @Test
    void anUncoveredChildPaysTheDiscountedUnitUnderAFixedPriceOffer() {
        // No children policy → the child pays the full adult fare, so under the offer it pays the offer price too.
        BookingQuote quote = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(fixedPriceOffer("39.00", DEPARTURE)), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(1, List.of(6))), TestTime.NOW);

        assertThat(quote.net()).isEqualTo(eur("100.00"));
        assertThat(quote.offerSaving()).isEqualTo(eur("22.00")); // adult and child both 50 → 39
    }

    @Test
    void aGroupFixedPriceOfferIsTheWholeGroupsPrice() {
        // Group brackets price the party as one flat — there the fixed price IS the whole group's price,
        // matching the calendar's bracket rates.
        BookingQuote quote = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(DEPARTURE, bracket(1, 4, "200.00"))), List.of(dailySchedule(8, "10:00")),
                List.of(), List.of(fixedPriceOffer("150.00", DEPARTURE)),
                config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30))
                .bookingQuote(request(DEPARTURE, "10:00", new Party(3, List.of())), TestTime.NOW);

        assertThat(quote.net()).isEqualTo(eur("200.00"));
        assertThat(quote.offerSaving()).isEqualTo(eur("50.00"));
    }

    @Test
    void aFixedPriceAboveTheUnitNeverApplies() {
        // 60 does not lower a 50 unit — no offer. Resolved against the party net (100) it would have "lowered"
        // the price to 60 and granted a phantom 40 saving.
        BookingQuote quote = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(fixedPriceOffer("60.00", DEPARTURE)), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(2, List.of())), TestTime.NOW);

        assertThat(quote.offerId()).isNull();
        assertThat(quote.offerSaving()).isNull();
    }

    @Test
    void malformedStartTimeThrowsInvalidStartTime() {
        assertThatThrownBy(() -> commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .bookingQuote(request(DEPARTURE, "99:99", new Party(2, List.of())), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.InvalidStartTime.class);
    }

    @Test
    void stopSaledDepartureThrowsStopSaled() {
        assertThatThrownBy(() -> commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(stopSale(DEPARTURE, DEPARTURE, "09:00")), List.of(), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(2, List.of())), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.StopSaled.class);
    }

    @Test
    void aSlotNoScheduleRunsThrowsDepartureNotOffered() {
        assertThatThrownBy(() -> commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .bookingQuote(request(DEPARTURE, "10:00", new Party(2, List.of())), TestTime.NOW)) // schedule only runs 09:00
                .isInstanceOf(BookingQuotationException.DepartureNotOffered.class);
    }

    @Test
    void aDepartureWithinTheReleaseWindowThrowsWithinReleaseWindow() {
        // Tomorrow is produced by the daily schedule but inside its default 7-day booking lead.
        assertThatThrownBy(() -> commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", LocalDate.now())), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .bookingQuote(request(LocalDate.now().plusDays(1), "09:00", new Party(2, List.of())), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.WithinReleaseWindow.class);
    }

    @Test
    void aBookableDepartureWithNoRuleThrowsNotPriced() {
        assertThatThrownBy(() -> commercials(excursion(ExcursionType.SHARED),
                List.of(), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(2, List.of())), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.NotPriced.class);
    }

    @Test
    void aPartyLargerThanTheSeatsThrowsNoAvailability() {
        // 20 produced seats; a party of 21 (20 adults + 1 child = 21 pax) does not fit.
        assertThatThrownBy(() -> commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults())
                .bookingQuote(request(DEPARTURE, "09:00", new Party(20, List.of(4))), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.NoAvailability.class)
                .satisfies(ex -> {
                    BookingQuotationException.NoAvailability na = (BookingQuotationException.NoAvailability) ex;
                    assertThat(na.requestedPax()).isEqualTo(21);
                    assertThat(na.availableSeats()).isEqualTo(20);
                });
    }
}
