package com.example.demo.catalog.internal.domain.commercials.pricing;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * A Private rule prices the covering bracket as {@code basePrice + pricePerPerson × pax} — a flat whole-group
 * amount plus an optional per-head rate. Pure {@link PriceRule#baseCost} tests.
 */
class PrivatePriceRuleTest {

    private static final UUID EXCURSION_ID = UUID.randomUUID();
    private static final LocalDate START_FROM = LocalDate.of(2099, 1, 1);

    private static PriceRule rule(GroupBracketInput... brackets) {
        return PriceRule.create(EXCURSION_ID, ExcursionType.PRIVATE, Currency.EUR,
                new PriceRuleInput(null, List.of(brackets), START_FROM, null, null, null, List.of(), 0));
    }

    private static Party party(int pax) {
        return new Party(pax, List.of());
    }

    @Test
    void baseCostAddsThePerHeadRateToTheBasePrice() {
        // bracket 4–6: basePrice 100 + pricePerPerson 50; 5 pax → 100 + 50×5 = 350
        Optional<Money> cost = rule(new GroupBracketInput(4, 6, "100.00", "50.00")).baseCost(party(5));

        assertThat(cost).isPresent();
        assertThat(cost.get().amount()).isEqualByComparingTo("350.00");
    }

    @Test
    void baseCostIsTheBasePriceWhenNoPerHeadRate() {
        // pricePerPerson omitted → flat whole-group price, unaffected by pax (back-compat with the old flat model)
        Optional<Money> cost = rule(new GroupBracketInput(1, 4, "200.00", null)).baseCost(party(3));

        assertThat(cost).isPresent();
        assertThat(cost.get().amount()).isEqualByComparingTo("200.00");
    }

    @Test
    void childrenCountAsFullPaxForThePerHeadRate() {
        // 2 adults + 2 children = 4 pax; 100 + 50×4 = 300 (PRIVATE age bands do not apply)
        Optional<Money> cost = rule(new GroupBracketInput(4, 6, "100.00", "50.00")).baseCost(new Party(2, List.of(6, 8)));

        assertThat(cost).isPresent();
        assertThat(cost.get().amount()).isEqualByComparingTo("300.00");
    }

    @Test
    void pxSelectsTheCoveringBracketThenPricesIt() {
        // 5 pax skips the 1–4 bracket and prices the 5+ bracket: 250 + 30×5 = 400
        PriceRule rule = rule(new GroupBracketInput(1, 4, "150.00", "40.00"),
                new GroupBracketInput(5, null, "250.00", "30.00"));

        assertThat(rule.baseCost(party(5)).orElseThrow().amount()).isEqualByComparingTo("400.00");
    }
}
