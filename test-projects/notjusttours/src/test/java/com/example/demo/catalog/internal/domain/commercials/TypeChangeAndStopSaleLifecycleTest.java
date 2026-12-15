package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.bracket;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.commercials;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.groupRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.stopSale;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSale;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The two wave-1 money guards, at the aggregate level (pure in-memory, no Spring):
 *
 * <ul>
 *   <li><strong>D2 — type/rule kind mismatch:</strong> a rule whose pricing shape contradicts the excursion's
 *       type must never win a quote. Before the guard, a leftover per-person rule on a group-priced excursion
 *       billed a family per head against a group product (and vice versa) — wrong money on the live sales path.
 *       The cascade ({@link ExcursionCommercials#deactivateAllPriceRules}) wipes the slate on a type change;
 *       the resolver guard is the belt-and-braces for any row that slips through.</li>
 *   <li><strong>D3 — stop-sale lifecycle:</strong> lifting a stop-sale flips it INACTIVE but keeps the row;
 *       the coverage check must honour that, or the lifted stop-sale keeps shutting the very departures the
 *       lift was meant to reopen.</li>
 * </ul>
 */
class TypeChangeAndStopSaleLifecycleTest {

    private static final LocalDate FROM = LocalDate.now().plusDays(30);

    @Test
    void aLeftoverSharedRuleNeverPricesAPrivateExcursion() {
        // The excursion flipped SHARED → PRIVATE but a per-person rule survived (pre-cascade data).
        PriceRule leftoverShared = perPersonRule("50.00", FROM);
        ExcursionCommercials com = commercials(excursion(ExcursionType.PRIVATE),
                List.of(leftoverShared), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        // No departure may be priced by the wrong-shaped rule — the day simply is not sellable.
        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void aLeftoverGroupRuleNeverPricesASharedExcursion() {
        PriceRule leftoverGroup = groupRule(FROM, bracket(1, null, "300.00"));
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(leftoverGroup), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void aMatchingRuleStillPricesAfterTheGuard() {
        PriceRule shared = perPersonRule("50.00", FROM);
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(shared), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days()).hasSize(1);
    }

    @Test
    void theTypeChangeCascadeRetiresEveryActiveRuleExactlyOnce() {
        PriceRule ruleA = perPersonRule("50.00", FROM);
        PriceRule ruleB = perPersonRule("45.00", FROM.plusDays(10));
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(ruleA, ruleB), List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        assertThat(com.deactivateAllPriceRules()).isEqualTo(2);
        assertThat(com.priceRules()).allMatch(rule -> !rule.isActive());
        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days()).isEmpty(); // nothing prices any more
        assertThat(com.deactivateAllPriceRules()).isZero();          // idempotent — a redelivered event is a no-op
    }

    @Test
    void aLiftedStopSaleReopensItsDepartures() {
        PriceRule rule = perPersonRule("50.00", FROM);
        StopSale sale = stopSale(FROM, FROM, "09:00");
        ExcursionCommercials com = commercials(excursion(ExcursionType.SHARED),
                List.of(rule), List.of(dailySchedule(20, "09:00")), List.of(sale), List.of(), defaults());

        // Shut while the stop-sale is active …
        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0).status())
                .isEqualTo(RateCalendar.DepartureStatus.STOP_SALE);

        // … and genuinely reopened once it is lifted (the row survives as history, INACTIVE).
        com.removeStopSale(sale.id());
        assertThat(com.ratesForPeriod(FROM, FROM, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0).status())
                .isEqualTo(RateCalendar.DepartureStatus.AVAILABLE);
    }
}
