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
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the derived showcase "from" departure ({@link ExcursionCommercials#cheapestRate}) — the single
 * cheapest entry (by after-offer per-person) of {@code ratesForPeriod} across the config's rate window. Pure
 * in-memory aggregate — no Spring / DB.
 */
class ExcursionCommercialsCheapestRateTest {

    private static final LocalDate FROM = LocalDate.now().plusDays(30);

    @Test
    void sharedFromPriceIsThePerPersonRate() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(), List.of(),
                defaults());

        RateCalendar.Departure cheapest = com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW).orElseThrow();

        assertThat(cheapest.perPersonBase()).isEqualTo(eur("50.00"));
        assertThat(cheapest.perPersonFinal()).isEqualTo(eur("50.00"));
    }

    @Test
    void privateFromPriceIsPerPersonNotTheWholeGroup() {
        // referencePax = 4, the 1–4 bracket is 200.00 → per-person 50.00 (was 200.00 whole-group before).
        ExcursionCommercials com = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(FROM, bracket(1, 4, "200.00"))), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 4, 30));

        assertThat(com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW).orElseThrow().perPersonBase()).isEqualTo(eur("50.00"));
    }

    @Test
    void theCheapestIsTakenAfterTheBestOffer() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(percentageOffer(20, FROM)), defaults());

        RateCalendar.Departure cheapest = com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW).orElseThrow();

        assertThat(cheapest.perPersonBase()).isEqualTo(eur("50.00"));
        assertThat(cheapest.perPersonFinal()).isEqualTo(eur("40.00")); // 20% off
    }

    @Test
    void aCheaperRuleOnALaterDayWins() {
        // 50.00 from FROM; 40.00 only from FROM+5 → the cheapest in the window comes from a later day.
        PriceRule everyDay = perPersonRule("50.00", FROM);
        PriceRule laterCheaper = perPersonRule("40.00", FROM.plusDays(5));
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(everyDay, laterCheaper), List.of(dailySchedule(20, "09:00")), List.of(), List.of(),
                defaults());

        RateCalendar.Departure cheapest = com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW).orElseThrow();

        assertThat(cheapest.perPersonFinal()).isEqualTo(eur("40.00"));
        assertThat(cheapest.date()).isAfterOrEqualTo(FROM.plusDays(5));
    }

    @Test
    void theRateWindowBoundsTheScan() {
        // Priced only from FROM+10 → a 5-day window can't reach it, the default 30-day window can.
        List<PriceRule> rules = List.of(perPersonRule("50.00", FROM.plusDays(10)));
        List<com.example.demo.catalog.internal.domain.commercials.schedule.Schedule> schedules =
                List.of(dailySchedule(20, "09:00"));

        ExcursionCommercials narrow = commercials(excursion(ExcursionType.SHARED), rules, schedules, List.of(),
                List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 1, 5));
        assertThat(narrow.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW)).isEmpty();

        ExcursionCommercials wide = commercials(excursion(ExcursionType.SHARED), rules, schedules, List.of(),
                List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 1, 30));
        assertThat(wide.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW).orElseThrow().perPersonFinal()).isEqualTo(eur("50.00"));
    }

    @Test
    void aStopSaleOverTheWholeWindowLeavesNothing() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", FROM)), List.of(dailySchedule(20, "09:00")),
                List.of(stopSale(FROM, FROM.plusDays(60))), List.of(), defaults());

        assertThat(com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW)).isEmpty();
    }

    @Test
    void emptyWhenNothingIsSellable() {
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        assertThat(com.cheapestRate(FROM, TestTime.TODAY, TestTime.NOW)).isEmpty();
    }

    @Test
    void emptyWhenNoBracketCoversTheReferencePax() {
        // Only a 5–10 bracket, but referencePax = 3 → no rule can price the reference party.
        Optional<RateCalendar.Departure> cheapest = commercials(excursion(ExcursionType.PRIVATE),
                List.of(groupRule(FROM, bracket(5, 10, "350.00"))), List.of(dailySchedule(20, "09:00")), List.of(),
                List.of(), config(ConflictStrategy.CHEAPEST_FIRST, OfferStrategy.APPLY_BEST, 3, 30))
                .cheapestRate(FROM, TestTime.TODAY, TestTime.NOW);

        assertThat(cheapest).isEmpty();
    }
}
