package com.example.demo.cart.internal.cart.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.cart.TransferWay;
import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The editable defaults {@link TransferContextualFields} seeds into the three per-leg time fields from the leg's
 * own schedule — and, above all, that a freshly added item satisfies {@link TransferContextualTimeRules} rather
 * than starting out invalid.
 */
class TransferContextualSeedsTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 1);
    private static final LocalTime TIME = LocalTime.of(9, 0);

    private static PickupSnapshot place(LocationType type) {
        return new PickupSnapshot(UUID.randomUUID(), "slug", new Translated<>(Map.of(Language.ENGLISH, "Place")),
                UUID.randomUUID(), type);
    }

    private static TransferWay way(LocationType start, LocationType target, LocalDate date, LocalTime time) {
        return new TransferWay(TransferBreakdown.Leg.OUTBOUND, UUID.randomUUID(), UUID.randomUUID(),
                place(start), place(target), date, time, null, "Start", "Target", null, 90, 24, "Africa/Cairo");
    }

    private static String seeded(List<TransferWay> ways, String code) {
        return TransferContextualFields.forWays(ways).stream()
                .filter(field -> code.equals(field.code()))
                .findFirst()
                .map(field -> field.answers().get(0).value())
                .orElse(null);
    }

    @Test
    void anAirportPickupSeedsTheLandingWithTheServiceMoment() {
        List<TransferWay> ways = List.of(way(LocationType.AIRPORT, LocationType.HOTEL, DATE, TIME));

        assertThat(seeded(ways, "transfer.leg0.flight_arrival_time")).isEqualTo("2026-08-01T09:00");
        // Only the guest knows these — a seeded guess would reach ops looking like an answer.
        assertThat(seeded(ways, "transfer.leg0.flight_number")).isNull();
        assertThat(seeded(ways, "transfer.leg0.flight_departure_airport")).isNull();
    }

    @Test
    void anAirportDropoffSeedsTheWishedPickupAndTheTakeoffApart() {
        List<TransferWay> ways = List.of(way(LocationType.HOTEL, LocationType.AIRPORT, DATE, TIME));

        // The wished pickup defaults to the scheduled one; the takeoff to the platform's maximum lead time, so
        // the two can never be seeded equal (the rules require pickup strictly before takeoff).
        assertThat(seeded(ways, "transfer.leg0.hotel_pickup_time")).isEqualTo("2026-08-01T09:00");
        assertThat(seeded(ways, "transfer.leg0.flight_takeoff_time")).isEqualTo("2026-08-01T12:00");
        assertThat(seeded(ways, "transfer.leg0.room_number")).isNull();
    }

    @Test
    void aFreshlyAddedItemAlreadySatisfiesTheTimeRules() {
        for (List<TransferWay> ways : List.of(
                List.of(way(LocationType.AIRPORT, LocationType.HOTEL, DATE, TIME)),
                List.of(way(LocationType.HOTEL, LocationType.AIRPORT, DATE, TIME)),
                List.of(way(LocationType.AIRPORT, LocationType.AIRPORT, DATE, TIME)))) {
            BookingFields fields = new BookingFields(TransferContextualFields.forWays(ways));

            assertThat(TransferContextualTimeRules.satisfied(ways, fields))
                    .as("seeded times must sit inside their windows for %s → %s",
                            ways.get(0).pickup().type(), ways.get(0).dropoff().type())
                    .isTrue();
        }
    }

    @Test
    void theSeedsDoNotCompleteTheItemOnTheirOwn() {
        List<TransferWay> ways = List.of(way(LocationType.HOTEL, LocationType.AIRPORT, DATE, TIME));

        // The flight number, destination airport and room number are still required and empty — the pay gate
        // holds, and prefilling the times only saves typing.
        assertThat(new BookingFields(TransferContextualFields.forWays(ways)).complete()).isFalse();
    }

    @Test
    void aLegWithNoScheduleSeedsNothing() {
        List<TransferWay> ways = List.of(way(LocationType.HOTEL, LocationType.AIRPORT, null, null));

        assertThat(seeded(ways, "transfer.leg0.hotel_pickup_time")).isNull();
        assertThat(seeded(ways, "transfer.leg0.flight_takeoff_time")).isNull();
    }

    @Test
    void eachLegIsSeededFromItsOwnDay() {
        TransferWay outbound = way(LocationType.AIRPORT, LocationType.HOTEL, DATE, TIME);
        TransferWay back = new TransferWay(TransferBreakdown.Leg.RETURN, UUID.randomUUID(), UUID.randomUUID(),
                place(LocationType.HOTEL), place(LocationType.AIRPORT), LocalDate.of(2026, 8, 8),
                LocalTime.of(16, 30), null, "Start", "Target", null, 90, 24, "Africa/Cairo");
        List<TransferWay> ways = List.of(outbound, back);

        assertThat(seeded(ways, "transfer.leg0.flight_arrival_time")).isEqualTo("2026-08-01T09:00");
        assertThat(seeded(ways, "transfer.leg1.hotel_pickup_time")).isEqualTo("2026-08-08T16:30");
        assertThat(seeded(ways, "transfer.leg1.flight_takeoff_time")).isEqualTo("2026-08-08T19:30");
        assertThat(TransferContextualTimeRules.satisfied(ways,
                new BookingFields(TransferContextualFields.forWays(ways)))).isTrue();
    }
}
