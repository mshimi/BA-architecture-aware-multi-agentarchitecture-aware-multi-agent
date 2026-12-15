package com.example.demo.catalog.internal.web.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link CheapestRateView} — carries the shared departure shape beside the currency. */
class CheapestRateViewTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 12);

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    @Test
    void ofCarriesTheDepartureAndCurrency() {
        RateCalendar.Departure departure = RateCalendar.Departure.available(DATE, "09:00", 20,
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OfferKind.PERCENTAGE_DISCOUNT,
                eur("50.00"), eur("45.00"), List.of());

        CheapestRateView view = CheapestRateView.of(departure);

        assertThat(view.currency()).isEqualTo(Currency.EUR);
        assertThat(view.departure().startTime()).isEqualTo("09:00");
        assertThat(view.departure().perPersonBase()).isEqualByComparingTo("50.00");
        assertThat(view.departure().perPersonFinal()).isEqualByComparingTo("45.00");
    }
}
