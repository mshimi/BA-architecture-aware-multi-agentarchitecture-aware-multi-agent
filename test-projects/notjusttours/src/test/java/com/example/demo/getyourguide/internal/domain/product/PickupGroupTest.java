package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PickupGroupTest {
    private final UUID city = UUID.randomUUID();
    private PickupGroup.Area area(String amount, UUID city, Currency currency, int earliest) {
        return new PickupGroup.Area(UUID.randomUUID(), UUID.randomUUID(), city, currency,
                new BigDecimal(amount), earliest, 45);
    }

    @Test void equalPricesIgnoreDecimalScaleAndMembersAreImmutable() {
        var group = PickupGroup.from(PickupGroup.PricingPolicy.MATCHING_PRICE,
                List.of(area("50", city, Currency.EUR, 30), area("50.00", city, Currency.EUR, 30)));
        assertThat(group.transferAmount()).isEqualByComparingTo("50");
        assertThatThrownBy(() -> group.areas().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void highestPriceDoesNotAllowDifferentCitiesOrCurrencies() {
        var first = area("50", city, Currency.EUR, 30);
        for (var incompatible : List.of(area("70", UUID.randomUUID(), Currency.EUR, 30),
                area("70", city, Currency.USD, 30))) {
            assertThatThrownBy(() -> PickupGroup.from(PickupGroup.PricingPolicy.HIGHEST_PRICE, List.of(first, incompatible)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test void bothPricingPoliciesAllowDifferentPickupWindowsAndRetainThem() {
        var first = area("50", city, Currency.EUR, 30);
        for (var policy : PickupGroup.PricingPolicy.values()) {
            var amount = policy == PickupGroup.PricingPolicy.MATCHING_PRICE ? "50" : "70";
            var second = new PickupGroup.Area(UUID.randomUUID(), UUID.randomUUID(), city,
                    Currency.EUR, new BigDecimal(amount), 60, 90);
            var group = PickupGroup.from(policy, List.of(first, second));
            assertThat(group.areas()).containsExactlyInAnyOrder(first, second);
            assertThat(group.transferAmount()).isEqualByComparingTo(amount);
        }
    }

    @Test void missingSourceMetadataAndTamperedGroupTotalsAreRejected() {
        assertThatThrownBy(() -> area("50", null, Currency.EUR, 30)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PickupGroup(PickupGroup.PricingPolicy.HIGHEST_PRICE,
                List.of(area("50", city, Currency.EUR, 30), area("70", city, Currency.EUR, 30)),
                Currency.EUR, new BigDecimal("50"))).isInstanceOf(IllegalArgumentException.class);
    }
}

