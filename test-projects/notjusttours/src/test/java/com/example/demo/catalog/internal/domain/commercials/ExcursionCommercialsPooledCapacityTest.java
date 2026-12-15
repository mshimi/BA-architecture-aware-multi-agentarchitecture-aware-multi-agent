package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.pooledDailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsSoldSeatsTest.ledger;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.commercials.schedule.Schedule;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Real POOLED semantics (docs/features/seat-reservation.md): a pooled schedule's seats are ONE day
 * allotment shared across its start times — a sale on the 09:00 shrinks the 14:00 — where a per-departure
 * schedule sells every slot down independently. The mixed-kind case is deliberately conservative: seats may
 * be under-advertised, never oversold.
 */
class ExcursionCommercialsPooledCapacityTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate BOOKING = LocalDate.now();

    private static ExcursionCommercials commercials(SoldSeats soldSeats, Schedule... schedules) {
        return new ExcursionCommercials(excursion(ExcursionType.SHARED),
                List.of(perPersonRule("50.00", DEPARTURE.minusDays(1))),
                List.of(schedules), List.of(), List.of(), defaults(), soldSeats);
    }

    @Test
    void aPooledScheduleAdvertisesTheDayPoolMinusTheWholeDaysHolds() {
        // 10-seat day pool over two slots; 6 sold at 09:00 — BOTH slots now advertise the 4 that remain.
        ExcursionCommercials com = commercials(ledger(Map.of(DEPARTURE + "|09:00", 6)),
                pooledDailySchedule(10, "09:00", "14:00"));

        List<RateCalendar.Departure> departures =
                com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days().get(0).departures();

        assertThat(departures).hasSize(2);
        assertThat(departures).allSatisfy(departure -> assertThat(departure.seats()).isEqualTo(4));
    }

    @Test
    void aDayPoolSoldOutThroughOneSlotClosesEverySlot() {
        // The old trap (D5) inverted: 10 sold at 09:00 exhausts the pool — 14:00 must NOT sell another 10.
        ExcursionCommercials com = commercials(ledger(Map.of(DEPARTURE + "|09:00", 10)),
                pooledDailySchedule(10, "09:00", "14:00"));

        assertThat(com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days()).isEmpty();
    }

    @Test
    void holdsSpreadAcrossSlotsDrainTheOnePool() {
        ExcursionCommercials com = commercials(
                ledger(Map.of(DEPARTURE + "|09:00", 3, DEPARTURE + "|14:00", 4)),
                pooledDailySchedule(10, "09:00", "14:00"));

        List<RateCalendar.Departure> departures =
                com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days().get(0).departures();

        assertThat(departures).allSatisfy(departure -> assertThat(departure.seats()).isEqualTo(3)); // 10 − 7
    }

    @Test
    void theBookingQuoteRefusesAPartyTheDayPoolCannotSeat() {
        ExcursionCommercials com = commercials(ledger(Map.of(DEPARTURE + "|09:00", 8)),
                pooledDailySchedule(10, "09:00", "14:00"));

        // 14:00 has no holds of its own, but the DAY has only 2 seats left.
        assertThatThrownBy(() -> com.bookingQuote(
                new BookingRequest(DEPARTURE, BOOKING, "14:00", new Party(3, List.of()), null), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.NoAvailability.class)
                .hasMessageContaining("2 seat(s) available but 3 were requested");
    }

    @Test
    void perDepartureSlotsStayIndependentOfEachOther() {
        // The control: the same holds against a PER_DEPARTURE schedule leave the sibling slot untouched.
        ExcursionCommercials com = commercials(ledger(Map.of(DEPARTURE + "|09:00", 6)),
                dailySchedule(10, "09:00", "14:00"));

        List<RateCalendar.Departure> departures =
                com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days().get(0).departures();

        assertThat(departures.get(0).seats()).isEqualTo(4);  // 09:00: 10 − 6
        assertThat(departures.get(1).seats()).isEqualTo(10); // 14:00: untouched
    }

    @Test
    void mixedKindsOnOneSlotUnderAdvertiseButNeverOversell() {
        // A per-departure 10 and a pooled 10 both produce 09:00; 4 seats are held on the slot. True remaining
        // with perfect attribution would be 16; the conservative split subtracts the 4 on BOTH sides
        // (holds carry no schedule attribution): (10−4) + (10−4) = 12 — fewer advertised, none invented.
        ExcursionCommercials com = commercials(ledger(Map.of(DEPARTURE + "|09:00", 4)),
                dailySchedule(10, "09:00"), pooledDailySchedule(10, "09:00", "14:00"));

        List<RateCalendar.Departure> departures =
                com.ratesForPeriod(DEPARTURE, DEPARTURE, TestTime.TODAY, TestTime.NOW).days().get(0).departures();

        assertThat(departures.get(0).seats()).isEqualTo(12);
        assertThat(departures.get(1).seats()).isEqualTo(6); // 14:00 is pooled-only: 10 − 4 day holds
    }

    @Test
    void pooledSchedulesCreateAgain() {
        // The 2026-09-05 interim reject is lifted — POOLED is a real, selectable capacity strategy now.
        assertThat(pooledDailySchedule(10, "09:00").capacity().seats()).isEqualTo(10);
    }
}
