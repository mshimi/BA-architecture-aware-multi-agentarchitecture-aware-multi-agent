package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the {@link SoldSeats} subtraction — the seat-ledger window the aggregate takes off its
 * produced supply in both the calendar ({@code ratesForPeriod}) and the single-booking path
 * ({@code priceDeparture} / {@code bookingQuote}). Pure in-memory aggregate — no Spring / DB; the ledger is a
 * map-backed stub keyed {@code "date|slot"}.
 */
class ExcursionCommercialsSoldSeatsTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate BOOKING = LocalDate.now();

    /** A ledger stub: {@code "date|slot" → seats sold}; everything else unsold. Day sums fall out of the map. */
    static SoldSeats ledger(Map<String, Integer> sold) {
        return (from, to) -> new SoldSeats.Window() {
            @Override
            public int held(LocalDate date, String slot) {
                return sold.getOrDefault(date + "|" + slot, 0);
            }

            @Override
            public int heldOn(LocalDate date) {
                String prefix = date + "|";
                return sold.entrySet().stream()
                        .filter(entry -> entry.getKey().startsWith(prefix))
                        .mapToInt(Map.Entry::getValue)
                        .sum();
            }
        };
    }

    private static ExcursionCommercials commercials(int seats, SoldSeats soldSeats, String... slots) {
        return new ExcursionCommercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE.minusDays(1))),
                List.of(dailySchedule(seats, slots)), List.of(), List.of(), defaults(), soldSeats);
    }

    @Test void channelFactsKeepSupplyAndCommitmentsSeparateEvenWhenSoldOut(){
        var com=commercials(20,ledger(Map.of(DEPARTURE+"|09:00",20)),"09:00","14:00");
        var day=com.channelSeats(DEPARTURE,DEPARTURE).getFirst();
        assertThat(day.heldOnDay()).isEqualTo(20);assertThat(day.slots()).hasSize(2);
        var morning=day.slots().stream().filter(s->s.startTime().equals(java.time.LocalTime.of(9,0))).findFirst().orElseThrow();
        assertThat(morning.perDepartureCapacity()).isEqualTo(20);assertThat(morning.heldOnSlot()).isEqualTo(20);
    }
    @Test
    void theCalendarSubtractsSoldSeatsFromTheSupply() {
        ExcursionCommercials com = commercials(20, ledger(Map.of(DEPARTURE + "|09:00", 5)), "09:00");

        RateCalendar.Departure departure = com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW)
                .days().get(0).departures().get(0);

        assertThat(departure.seats()).isEqualTo(15); // 20 produced − 5 sold
    }

    @Test
    void aFullySoldSlotDropsOffTheCalendarWhileItsSiblingStays() {
        ExcursionCommercials com = commercials(20,
                ledger(Map.of(DEPARTURE + "|09:00", 20)), "09:00", "14:00");

        List<RateCalendar.Departure> departures = com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW)
                .days().get(0).departures();

        assertThat(departures).hasSize(1); // 09:00 is gone — every produced seat is sold
        assertThat(departures.get(0).startTime()).isEqualTo("14:00");
        assertThat(departures.get(0).seats()).isEqualTo(20);
    }

    @Test
    void aFullySoldOnlySlotRemovesTheWholeDay() {
        ExcursionCommercials com = commercials(20, ledger(Map.of(DEPARTURE + "|09:00", 20)), "09:00");

        assertThat(com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void priceDepartureReportsTheRemainingSeatsAndStillPrices() {
        ExcursionCommercials com = commercials(20, ledger(Map.of(DEPARTURE + "|09:00", 18)), "09:00");

        DeparturePricing pricing = com.priceDeparture(
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(2, List.of()), null), TestTime.NOW).orElseThrow();

        assertThat(pricing.seats()).isEqualTo(2); // 20 − 18: exactly the party still fits
    }

    @Test
    void aPartyLargerThanTheRemainderIsRefusedWithTheRemainingCount() {
        ExcursionCommercials com = commercials(20, ledger(Map.of(DEPARTURE + "|09:00", 18)), "09:00");

        assertThatThrownBy(() -> com.bookingQuote(
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(3, List.of()), null), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.NoAvailability.class)
                .hasMessageContaining("2 seat(s) available but 3 were requested");
    }

    @Test
    void aFullySoldDepartureIsRefusedAsNoAvailabilityNotAsUnreleased() {
        ExcursionCommercials com = commercials(20, ledger(Map.of(DEPARTURE + "|09:00", 20)), "09:00");

        assertThatThrownBy(() -> com.bookingQuote(
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(1, List.of()), null), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.NoAvailability.class)
                .hasMessageContaining("0 seat(s) available");
    }

    @Test
    void withoutALedgerTheOldSupplyOnlyBehaviourStands() {
        // The six-arg constructor — every pre-ledger call site and test — must behave exactly as before.
        ExcursionCommercials com = new ExcursionCommercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE.minusDays(1))),
                List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());

        assertThat(com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days().get(0).departures().get(0).seats())
                .isEqualTo(20);
    }
}
