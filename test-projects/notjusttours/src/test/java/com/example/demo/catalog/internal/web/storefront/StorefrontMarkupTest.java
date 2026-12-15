package com.example.demo.catalog.internal.web.storefront;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The storefront markup layer — {@link StorefrontMarkup#apply} rounds the markup part {@code HALF_UP} to the
 * currency's minor units and adds it (matching the cart's {@code MarkedUpPrice}), and each view's {@code markUp}
 * applies it to every NET price it carries.
 */
class StorefrontMarkupTest {

    private static final BigDecimal FIFTY = new BigDecimal("50");

    @Test
    void applyMarksUpAndRoundsLikeTheCart() {
        // 50.00 + 50% = 75.00 (matches MarkedUpPrice.of(50, 50).sales()).
        assertThat(StorefrontMarkup.apply(new BigDecimal("50.00"), FIFTY, Currency.EUR)).isEqualByComparingTo("75.00");
        // 33.33 × 0.5 = 16.665 → 16.67 (HALF_UP) → 50.00.
        assertThat(StorefrontMarkup.apply(new BigDecimal("33.33"), FIFTY, Currency.EUR)).isEqualByComparingTo("50.00");
        // A non-round percentage still rounds to minor units: 100 × 12.5% = 12.50 → 112.50.
        assertThat(StorefrontMarkup.apply(new BigDecimal("100.00"), new BigDecimal("12.5"), Currency.EUR))
                .isEqualByComparingTo("112.50");
    }

    @Test
    void applyPassesNullInputsThrough() {
        assertThat(StorefrontMarkup.apply(null, FIFTY, Currency.EUR)).isNull();
        assertThat(StorefrontMarkup.apply(new BigDecimal("10.00"), null, Currency.EUR)).isEqualByComparingTo("10.00");
        assertThat(StorefrontMarkup.apply(new BigDecimal("10.00"), FIFTY, null)).isEqualByComparingTo("10.00");
    }

    @Test
    void liveBlockMarksUpBothFromPrices() {
        StorefrontLiveExcursionView.Live live = StorefrontLiveExcursionView.Live.builder()
                .currency(Currency.EUR)
                .fromPrice(new BigDecimal("100.00"))
                .fromPriceAfterOffer(new BigDecimal("90.00"))
                .hasUpcomingDeparture(true)
                .build()
                .markUp(FIFTY);

        assertThat(live.currency()).isEqualTo(Currency.EUR); // markUp does not relabel (convertTo does)
        assertThat(live.fromPrice()).isEqualByComparingTo("150.00");
        assertThat(live.fromPriceAfterOffer()).isEqualByComparingTo("135.00");
        assertThat(live.hasUpcomingDeparture()).isTrue();
    }

    @Test
    void calendarMarksUpPerPersonAndGroupPrices() {
        RateCalendar.GroupRate group = new RateCalendar.GroupRate(1, 4,
                money("200.00"), money("20.00"), money("200.00"), money("20.00"),
                money("200.00"), money("50.00"), money("200.00"), money("50.00"));
        RateCalendar.Departure departure = RateCalendar.Departure.available(
                LocalDate.of(2026, 8, 15), "09:00", 20, null, null, null, null,
                money("50.00"), money("45.00"), List.of(group));
        RateCalendar calendar = new RateCalendar(Currency.EUR, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31),
                null, 0, List.of(), List.of(), List.of(new RateCalendar.Day(LocalDate.of(2026, 8, 15), List.of(departure))));

        StorefrontCalendarView.Departure marked =
                StorefrontCalendarView.of(calendar).markUp(FIFTY).days().get(0).departures().get(0);

        assertThat(marked.perPersonBase()).isEqualByComparingTo("75.00");   // 50 + 50%
        assertThat(marked.perPersonFinal()).isEqualByComparingTo("67.50");  // 45 + 50%
        assertThat(marked.groups().get(0).basePrice()).isEqualByComparingTo("300.00"); // 200 + 50%
        assertThat(marked.groups().get(0).pricePerPerson()).isEqualByComparingTo("30.00"); // 20 + 50%
    }

    private static com.example.demo.shared.domain.money.Money money(String amount) {
        return com.example.demo.shared.domain.money.Money.of(new BigDecimal(amount), Currency.EUR);
    }
}
