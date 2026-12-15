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
import tools.jackson.databind.json.JsonMapper;

/** Unit tests for {@link RateCalendarView} — day/departure mapping, money flattened, and Shared vs Private groups. */
class RateCalendarViewTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 12);
    private static final UUID SCHEDULE_ID = UUID.randomUUID();
    private static final UUID RULE_ID = UUID.randomUUID();
    private static final UUID OFFER_ID = UUID.randomUUID();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private static RateCalendar.Departure sharedDeparture() {
        return RateCalendar.Departure.available(DATE, "09:00", 12, SCHEDULE_ID, RULE_ID, null, null,
                eur("45.00"), eur("45.00"), List.of());
    }

    private static RateCalendar.Departure privateDeparture() {
        return RateCalendar.Departure.available(DATE, "10:00", 8, SCHEDULE_ID, RULE_ID, OFFER_ID,
                OfferKind.PERCENTAGE_DISCOUNT, eur("50.00"), eur("45.00"),
                List.of(new RateCalendar.GroupRate(1, 4,
                        eur("200.00"), eur("50.00"),      // basePrice, pricePerPerson
                        eur("180.00"), eur("45.00"),      // basePriceFinal, pricePerPersonFinal
                        eur("250.00"), eur("250.00"),     // minPaxGroupPrice, minPaxPerPerson (floor at 1 pax)
                        eur("225.00"), eur("225.00"))));  // minPaxGroupPriceFinal, minPaxPerPersonFinal
    }

    @Test
    void ofMapsDaysDeparturesAndFlattensMoney() {
        RateCalendar calendar = new RateCalendar(Currency.EUR, DATE, DATE.plusDays(1), DATE.plusDays(1), 0, List.of(),
                List.of(), List.of(new RateCalendar.Day(DATE, List.of(privateDeparture()))));

        RateCalendarView view = RateCalendarView.of(calendar);

        assertThat(view.currency()).isEqualTo(Currency.EUR);
        assertThat(view.from()).isEqualTo(DATE);
        assertThat(view.to()).isEqualTo(DATE.plusDays(1));

        RateCalendarView.Departure dep = view.days().get(0).departures().get(0);
        assertThat(dep.startTime()).isEqualTo("10:00");
        assertThat(dep.seats()).isEqualTo(8);
        assertThat(dep.scheduleId()).isEqualTo(SCHEDULE_ID);
        assertThat(dep.priceRuleId()).isEqualTo(RULE_ID);
        assertThat(dep.offerId()).isEqualTo(OFFER_ID);
        assertThat(dep.perPersonBase()).isEqualByComparingTo("50.00"); // plain BigDecimal, not a Money object
        assertThat(dep.perPersonFinal()).isEqualByComparingTo("45.00");
        RateCalendarView.Group group = dep.groups().get(0);
        assertThat(group.basePrice()).isEqualByComparingTo("200.00");
        assertThat(group.pricePerPerson()).isEqualByComparingTo("50.00");
        assertThat(group.basePriceFinal()).isEqualByComparingTo("180.00");
        assertThat(group.pricePerPersonFinal()).isEqualByComparingTo("45.00");
        assertThat(group.minPaxGroupPrice()).isEqualByComparingTo("250.00");
        assertThat(group.minPaxPerPerson()).isEqualByComparingTo("250.00");
        assertThat(group.minPaxGroupPriceFinal()).isEqualByComparingTo("225.00");
        assertThat(group.minPaxPerPersonFinal()).isEqualByComparingTo("225.00");
    }

    @Test
    void sharedDepartureOmitsGroupsButPrivateKeepsThem() {
        String sharedJson = JSON.writeValueAsString(RateCalendarView.of(new RateCalendar(
                Currency.EUR, DATE, DATE, DATE, 0, List.of(), List.of(), List.of(new RateCalendar.Day(DATE, List.of(sharedDeparture()))))));
        String privateJson = JSON.writeValueAsString(RateCalendarView.of(new RateCalendar(
                Currency.EUR, DATE, DATE, DATE, 0, List.of(), List.of(), List.of(new RateCalendar.Day(DATE, List.of(privateDeparture()))))));

        assertThat(sharedJson).doesNotContain("groups"); // NON_EMPTY drops the empty [] entirely
        assertThat(privateJson).contains("\"groups\"");   // Private brackets are still rendered
    }
}
