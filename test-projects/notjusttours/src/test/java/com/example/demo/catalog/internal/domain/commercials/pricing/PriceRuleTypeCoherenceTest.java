package com.example.demo.catalog.internal.domain.commercials.pricing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The price-rule structure must match the excursion type: a Shared rule is per-person (no brackets), a Private
 * rule is group-bracket (no per-person price). Pure factory tests over {@link PriceRule#create}.
 */
class PriceRuleTypeCoherenceTest {

    private static final UUID EXCURSION_ID = UUID.randomUUID();
    private static final LocalDate START_FROM = LocalDate.of(2099, 1, 1);

    private static PriceRuleInput input(String pricePerPerson, List<GroupBracketInput> brackets) {
        return new PriceRuleInput(pricePerPerson, brackets, START_FROM, null, null, null, List.of(), 0);
    }

    @Test
    void sharedWithPerPersonPriceAndNoBracketsBuildsAPerPersonRule() {
        PriceRule rule = PriceRule.create(EXCURSION_ID, ExcursionType.SHARED, Currency.EUR,
                input("50.00", List.of()));

        assertThat(rule).isInstanceOf(SharedPriceRule.class);
    }

    @Test
    void sharedCarryingGroupBracketsIsRejected() {
        PriceRuleInput in = input("50.00", List.of(new GroupBracketInput(1, 4, "200.00", "0.00")));

        assertThatThrownBy(() -> PriceRule.create(EXCURSION_ID, ExcursionType.SHARED, Currency.EUR, in))
                .isInstanceOf(CommercialsException.InvalidPriceRule.class)
                .hasMessageContaining("must not carry group brackets");
    }

    @Test
    void privateWithBracketsAndNoPerPersonPriceBuildsAGroupBracketRule() {
        PriceRule rule = PriceRule.create(EXCURSION_ID, ExcursionType.PRIVATE, Currency.EUR,
                input(null, List.of(new GroupBracketInput(1, 4, "200.00", "0.00"))));

        assertThat(rule).isInstanceOf(PrivatePriceRule.class);
    }

    @Test
    void privateCarryingAPerPersonPriceIsRejected() {
        PriceRuleInput in = input("50.00", List.of(new GroupBracketInput(1, 4, "200.00", "0.00")));

        assertThatThrownBy(() -> PriceRule.create(EXCURSION_ID, ExcursionType.PRIVATE, Currency.EUR, in))
                .isInstanceOf(CommercialsException.InvalidPriceRule.class)
                .hasMessageContaining("must not carry a per-person price");
    }
}