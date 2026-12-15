package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.bracket;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.commercials;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.config;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.eur;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.explicitDatesSchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.groupRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.percentageOffer;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.stopSale;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.weeklySchedule;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the party-less {@link ExcursionCommercials#ratesForPeriod} rate calendar. A departure appears
 * only when it is scheduled, bookable and priceable; each carries its per-person price (before / after the best
 * offer), the group brackets for a Private excursion, and the resolving ids. Pure in-memory aggregate — no Spring.
 */
class ExcursionCommercialsRatesForPeriodTest {

    // Well beyond the schedule's default 7-day booking lead, so departures in the window are bookable.
    private static final LocalDate FROM = LocalDate.now().plusDays(30);

    @Test
    void aSharedDepartureCarriesThePerPersonBaseAndResolvingIds() {
        Schedule schedule = dailySchedule(20, "09:00");
        PriceRule rule = perPersonRule("50.00", FROM);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(rule), List.of(schedule), List.of(), List.of(), defaults());

        RateCalendar calendar = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW);

        assertThat(calendar.currency()).isEqualTo(Currency.EUR);
        assertThat(calendar.days()).hasSize(1);
        RateCalendar.Day day = calendar.days().get(0);
        assertThat(day.date()).isEqualTo(FROM);
        assertThat(day.departures()).hasSize(1);

        RateCalendar.Departure departure = day.departures().get(0);
        assertThat(departure.date()).isEqualTo(FROM);
        assertThat(departure.startTime()).isEqualTo("09:00");
        assertThat(departure.seats()).isEqualTo(20);
        assertThat(departure.scheduleId()).isEqualTo(schedule.id());
        assertThat(departure.priceRuleId()).isEqualTo(rule.id());
        assertThat(departure.offerId()).isNull();
        assertThat(departure.perPersonBase()).isEqualTo(eur("50.00"));
        assertThat(departure.perPersonFinal()).isEqualTo(eur("50.00")); // no offer
        assertThat(departure.groups()).isEmpty();
    }

    @Test
    void aPrivateDepartureCarriesThePerPersonHeadlineAndTheGroupBrackets() {
        // referencePax = 4 → base = the 1–4 bracket (200.00) → per-person 50.00.
        PriceRule rule = groupRule(FROM, bracket(1, 4, "200.00"), bracket(5, 10, "350.00"));
        ExcursionCommercials com = commercials(excursion(ExcursionType.PRIVATE),
                List.of(rule), List.of(dailySchedule(20, "09:00")), List.of(), List.of(),
                config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30));

        RateCalendar.Departure departure = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.perPersonBase()).isEqualTo(eur("50.00")); // 200.00 ÷ 4
        assertThat(departure.groups()).hasSize(2);
        RateCalendar.GroupRate first = departure.groups().get(0);
        assertThat(first.paxFrom()).isEqualTo(1);
        assertThat(first.paxTo()).isEqualTo(4);
        assertThat(first.basePrice()).isEqualTo(eur("200.00"));       // fixed group cost
        assertThat(first.pricePerPerson()).isEqualTo(eur("0.00"));    // flat bracket → no per-head cost
        assertThat(first.minPaxGroupPrice()).isEqualTo(eur("200.00"));
        assertThat(first.minPaxPerPerson()).isEqualTo(eur("200.00")); // 200.00 ÷ paxFrom(1)
        assertThat(departure.groups().get(1).minPaxGroupPrice()).isEqualTo(eur("350.00"));
    }

    @Test
    void anOfferLowersThePerPersonFinalAndCarriesItsId() {
        Offer offer = percentageOffer(10, FROM);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(offer), defaults());

        RateCalendar.Departure departure = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.perPersonBase()).isEqualTo(eur("50.00"));
        assertThat(departure.perPersonFinal()).isEqualTo(eur("45.00")); // 10% off
        assertThat(departure.offerId()).isEqualTo(offer.id());
    }

    @Test
    void offerStrategyNoneKeepsTheFinalEqualToBase() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(10, FROM)),
                config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.NONE, 1, 30));

        RateCalendar.Departure departure = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.offerId()).isNull();
        assertThat(departure.perPersonFinal()).isEqualTo(departure.perPersonBase());
    }

    @Test
    void anOfferThatDoesNotLowerThePriceIsIgnored() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(0, FROM)), defaults()); // 0% saves nothing

        RateCalendar.Departure departure = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.offerId()).isNull();
        assertThat(departure.perPersonFinal()).isEqualTo(eur("50.00"));
    }

    @Test
    void noScheduleYieldsAnEmptyCalendar() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(), List.of(), List.of(), defaults());

        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void aScheduledSlotWithNoApplicablePriceIsOmitted() {
        // Schedule at 09:00 but the only rule is restricted to 08:00 → that slot is un-priceable (July/August case).
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM, List.of("08:00"), 0)), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults());

        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void aStopSaleMarksItsSlotStopSaleLeavingTheOthersAvailable() {
        StopSale morning = stopSale(FROM, FROM, "09:00"); // shuts 09:00 on FROM only
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00", "14:00")),
                List.of(morning), List.of(), defaults());

        List<RateCalendar.Departure> departures = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures();

        // The stop-saled slot is now surfaced as STOP_SALE (no price), not omitted; the other stays AVAILABLE.
        assertThat(departures).hasSize(2);
        RateCalendar.Departure shut = departures.get(0);
        assertThat(shut.startTime()).isEqualTo("09:00");
        assertThat(shut.status()).isEqualTo(RateCalendar.DepartureStatus.STOP_SALE);
        assertThat(shut.perPersonBase()).isNull();
        assertThat(shut.perPersonFinal()).isNull();
        assertThat(shut.seats()).isNull();

        RateCalendar.Departure open = departures.get(1);
        assertThat(open.startTime()).isEqualTo("14:00");
        assertThat(open.status()).isEqualTo(RateCalendar.DepartureStatus.AVAILABLE);
        assertThat(open.perPersonBase()).isEqualTo(eur("50.00"));
    }

    @Test
    void departuresWithinTheBookingLeadAreNotBookable() {
        // Tomorrow..+3 days sits inside the schedule's default 7-day lead → nothing bookable.
        LocalDate soon = LocalDate.now().plusDays(1);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", LocalDate.now())), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults());

        assertThat(com.ratesForPeriod(soon, soon.plusDays(2), TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void multipleSlotsPerDayAreReturnedAscending() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "14:00", "09:00")),
                List.of(), List.of(), defaults());

        List<RateCalendar.Departure> departures = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures();

        assertThat(departures).extracting(RateCalendar.Departure::startTime).containsExactly("09:00", "14:00");
    }

    @Test
    void seatsSumAcrossActiveSchedulesAtTheSameSlot() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00"), dailySchedule(15, "09:00")),
                List.of(), List.of(), defaults());

        RateCalendar.Departure departure = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.seats()).isEqualTo(35);
    }

    @Test
    void aWeeklyPatternOnlyAppearsOnItsWeekdays() {
        LocalDate monday = FROM.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)),
                List.of(weeklySchedule(20, java.util.Set.of(DayOfWeek.MONDAY), "09:00")),
                List.of(), List.of(), defaults());

        RateCalendar calendar = com.ratesForPeriod(monday, monday.plusDays(6), TestTime.TODAY, TestTime.NOW); // exactly one week

        assertThat(calendar.days()).hasSize(1);
        assertThat(calendar.days().get(0).date()).isEqualTo(monday);
    }

    @Test
    void anExplicitDatesPatternOnlyAppearsOnThoseDates() {
        LocalDate d1 = FROM;
        LocalDate d2 = FROM.plusDays(3);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)),
                List.of(explicitDatesSchedule(20, List.of(d1, d2), "09:00")),
                List.of(), List.of(), defaults());

        RateCalendar calendar = com.ratesForPeriod(FROM, FROM.plusDays(6), TestTime.TODAY, TestTime.NOW);

        assertThat(calendar.days()).extracting(RateCalendar.Day::date).containsExactly(d1, d2);
    }

    @Test
    void cheapestFirstAmongCompetingRulesPicksTheCheaperRule() {
        PriceRule pricey = perPersonRule("60.00", FROM);
        PriceRule cheap = perPersonRule("40.00", FROM);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(pricey, cheap), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        RateCalendar.Departure departure = com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.priceRuleId()).isEqualTo(cheap.id());
        assertThat(departure.perPersonBase()).isEqualTo(eur("40.00"));
    }

    @Test
    void applyOfferFalseLeavesTheFinalEqualToBaseWithNoOfferId() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(10, FROM)), defaults());

        // applyRelease = true (departures are 30 days out, bookable), applyOffer = false.
        RateCalendar.Departure departure =
                com.ratesForPeriod(FROM, FROM, false, true, LocalDate.now(), TestTime.NOW).days().get(0).departures().get(0);

        assertThat(departure.offerId()).isNull();
        assertThat(departure.perPersonFinal()).isEqualTo(eur("50.00"));
        assertThat(departure.perPersonBase()).isEqualTo(eur("50.00"));
    }

    @Test
    void applyReleaseFalseShowsDeparturesThatAreNotYetBookable() {
        LocalDate soon = LocalDate.now().plusDays(1); // inside the schedule's default 7-day booking lead
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", LocalDate.now())), List.of(dailySchedule(20, "09:00")),
                List.of(), List.of(), defaults());

        // With the release gating on, nothing is bookable yet.
        assertThat(com.ratesForPeriod(soon, soon, true, true, LocalDate.now(), TestTime.NOW).days()).isEmpty();
        // With it off, the produced departure shows.
        RateCalendar released = com.ratesForPeriod(soon, soon, true, false, LocalDate.now(), TestTime.NOW);
        assertThat(released.days()).hasSize(1);
        assertThat(released.days().get(0).departures().get(0).seats()).isEqualTo(20);
    }

    @Test
    void fromAfterToYieldsAnEmptyCalendar() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(), List.of(),
                defaults());

        assertThat(com.ratesForPeriod(FROM.plusDays(5), FROM, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }
}
