package com.example.demo.catalog.internal.domain.commercials;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * {@link Pricing#resolveRule} under each {@link ConflictStrategy} — pure in-memory ordering tests over the
 * same three overlapping rules, so the strategies' different winners are visible side by side:
 *
 * <ul>
 * <li>{@code open50} — 50 EUR, priority 0, created first, no narrowing constraints (score 0)</li>
 * <li>{@code slot40} — 40 EUR, priority 5, created second, start-time + booking window + closed departure
 * window (score 7)</li>
 * <li>{@code closed45} — 45 EUR, priority 10, created last, closed departure window only (score 1)</li>
 * </ul>
 */
class PricingConflictStrategyTest {

    private static final UUID EXCURSION = UUID.randomUUID();
    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate BOOKING = LocalDate.now();
    private static final Party TWO_ADULTS = new Party(2, List.of());

    // Priority.of treats non-positive as "default 100", so every test rule carries an explicit positive
    // priority — an accidental 0 would silently outrank everything.
    private final PriceRule open50 = rule("50.00", null, false, List.of(), 1);
    private final PriceRule slot40 = rule("40.00", DEPARTURE.plusDays(60), true, List.of("08:00"), 5);
    private final PriceRule closed45 = rule("45.00", DEPARTURE.plusDays(60), false, List.of(), 10);
    private final Pricing pricing = new Pricing(List.of(open50, slot40, closed45));

    private static PriceRule rule(String amount, LocalDate till, boolean boundedBooking, List<String> startTimes,
            int priority) {
        PriceRule rule = PriceRule.create(EXCURSION, ExcursionType.SHARED,
                com.example.demo.shared.domain.money.Currency.EUR,
                new PriceRuleInput(amount, List.of(), DEPARTURE.minusDays(60), till,
                        boundedBooking ? BOOKING.minusDays(10) : null,
                        boundedBooking ? BOOKING.plusDays(60) : null,
                        startTimes, priority));
        // NEWEST orders by createdAt (= Instant.now() at construction). Spin until the clock advances so the
        // next rule is created strictly later — back-to-back constructions can share a coarse clock tick.
        while (!java.time.Instant.now().isAfter(rule.createdAt())) {
            Thread.onSpinWait();
        }
        return rule;
    }

    private PriceRule resolve(ConflictStrategy strategy) {
        return pricing.resolveRule(DEPARTURE, BOOKING, "08:00", TWO_ADULTS, ExcursionType.SHARED, strategy)
                .orElseThrow();
    }

    @Test
    void cheapestFirstPicksTheLowestCost() {
        assertThat(resolve(ConflictStrategy.CHEAPEST_FIRST)).isSameAs(slot40);
    }

    @Test
    void newestPicksTheMostRecentlyCreatedRule() {
        assertThat(resolve(ConflictStrategy.NEWEST)).isSameAs(closed45);
    }

    @Test
    void priorityPicksTheHighestPriority() {
        assertThat(resolve(ConflictStrategy.PRIORITY)).isSameAs(closed45);
    }

    @Test
    void mostSpecificPicksTheMostConstrainedRule() {
        assertThat(resolve(ConflictStrategy.MOST_SPECIFIC)).isSameAs(slot40);
    }

    @Test
    void priorityTieBreaksByCheaperCost() {
        PriceRule cheap = rule("30.00", null, false, List.of(), 7);
        PriceRule dear = rule("60.00", null, false, List.of(), 7);
        Pricing tied = new Pricing(List.of(dear, cheap));
        assertThat(tied.resolveRule(DEPARTURE, BOOKING, "08:00", TWO_ADULTS, ExcursionType.SHARED,
                ConflictStrategy.PRIORITY).orElseThrow()).isSameAs(cheap);
    }

    @Test
    void specificityTieBreaksByHigherPriority() {
        PriceRule low = rule("30.00", DEPARTURE.plusDays(10), false, List.of(), 1);
        PriceRule high = rule("60.00", DEPARTURE.plusDays(10), false, List.of(), 9);
        Pricing tied = new Pricing(List.of(low, high));
        assertThat(tied.resolveRule(DEPARTURE, BOOKING, "08:00", TWO_ADULTS, ExcursionType.SHARED,
                ConflictStrategy.MOST_SPECIFIC).orElseThrow()).isSameAs(high);
    }

    @Test
    void inactiveAndNonMatchingRulesNeverWinWhateverTheStrategy() {
        PriceRule retired = rule("1.00", null, false, List.of(), 99);
        retired.deactivate();
        PriceRule otherSlot = rule("2.00", null, false, List.of("14:00"), 99);
        Pricing mixed = new Pricing(List.of(retired, otherSlot, open50));
        for (ConflictStrategy strategy : ConflictStrategy.values()) {
            assertThat(mixed.resolveRule(DEPARTURE, BOOKING, "08:00", TWO_ADULTS, ExcursionType.SHARED, strategy)
                    .orElseThrow()).isSameAs(open50);
        }
    }
}
