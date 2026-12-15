package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.TransferWay;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The built-in per-leg logistics generator: which fields each place-type combination triggers, per-leg de-dup,
 * deterministic ids, leg-prefixed labels, and the PER_BOOKING / required shape.
 */
class TransferContextualFieldsTest {

    private static PickupSnapshot place(LocationType type) {
        return new PickupSnapshot(UUID.randomUUID(), "slug", new Translated<>(Map.of(Language.ENGLISH, "Place")),
                UUID.randomUUID(), type);
    }

    private static TransferWay way(TransferBreakdown.Leg leg, LocationType start, LocationType target) {
        return new TransferWay(leg, UUID.randomUUID(), UUID.randomUUID(), place(start), place(target),
                LocalDate.of(2026, 8, 1), LocalTime.of(9, 0), null, "Start", "Target", null, 90, 24, "Africa/Cairo");
    }

    private static List<String> codes(List<BookingFields.Field> fields) {
        return fields.stream().map(BookingFields.Field::code).toList();
    }

    @Test
    void airportStartTriggersFlightFields() {
        List<BookingFields.Field> fields = TransferContextualFields.forWays(
                List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.AIRPORT, LocationType.HOTEL)));

        assertThat(codes(fields)).containsExactly(
                "transfer.leg0.flight_departure_airport",
                "transfer.leg0.flight_number",
                "transfer.leg0.flight_arrival_time");
        assertThat(fields).allSatisfy(f -> {
            assertThat(f.scope()).isEqualTo(BookingFields.Scope.PER_BOOKING);
            assertThat(f.required()).isTrue();
            assertThat(f.answers()).hasSize(1);
        });
    }

    @Test
    void hotelToAirportTriggersRoomAndFlightFieldsDeduped() {
        List<BookingFields.Field> fields = TransferContextualFields.forWays(
                List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.HOTEL, LocationType.AIRPORT)));

        // target=AIRPORT contributes destination/flight/room/takeoff/hotel-pickup; start=HOTEL's room_number de-dups.
        assertThat(codes(fields)).containsExactly(
                "transfer.leg0.destination_airport",
                "transfer.leg0.flight_number",
                "transfer.leg0.room_number",
                "transfer.leg0.flight_takeoff_time",
                "transfer.leg0.hotel_pickup_time");
        assertThat(codes(fields)).doesNotHaveDuplicates();
    }

    @Test
    void hotelStartOnlyTriggersRoomNumber() {
        List<BookingFields.Field> fields = TransferContextualFields.forWays(
                List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.HOTEL, LocationType.HOTEL)));

        assertThat(codes(fields)).containsExactly("transfer.leg0.room_number");
    }

    @Test
    void nonAirportNonHotelLegTriggersNothing() {
        assertThat(TransferContextualFields.forWays(
                List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.PORT, LocationType.RESTAURANT)))).isEmpty();
        // A leg with unknown (null) endpoint types contributes nothing either.
        TransferWay noTypes = new TransferWay(TransferBreakdown.Leg.OUTBOUND, UUID.randomUUID(), UUID.randomUUID(),
                null, null, LocalDate.of(2026, 8, 1), LocalTime.of(9, 0), null, "S", "T", null, 90, 24, "Africa/Cairo");
        assertThat(TransferContextualFields.forWays(List.of(noTypes))).isEmpty();
    }

    @Test
    void roundTripPrefixesEachLegAndKeepsLegOrder() {
        List<BookingFields.Field> fields = TransferContextualFields.forWays(List.of(
                way(TransferBreakdown.Leg.OUTBOUND, LocationType.AIRPORT, LocationType.HOTEL),
                way(TransferBreakdown.Leg.RETURN, LocationType.HOTEL, LocationType.AIRPORT)));

        assertThat(codes(fields)).containsExactly(
                "transfer.leg0.flight_departure_airport",
                "transfer.leg0.flight_number",
                "transfer.leg0.flight_arrival_time",
                "transfer.leg1.destination_airport",
                "transfer.leg1.flight_number",
                "transfer.leg1.room_number",
                "transfer.leg1.flight_takeoff_time",
                "transfer.leg1.hotel_pickup_time");
        // Leg-prefixed labels (English), so the storefront can group per-leg.
        assertThat(fields.get(0).label().get(Language.ENGLISH)).startsWith("Outbound — ");
        assertThat(fields.get(3).label().get(Language.ENGLISH)).startsWith("Return — ");
        // Contextual fields sort after the general (admin) fields.
        assertThat(fields.get(0).sortOrder()).isGreaterThanOrEqualTo(1000);
    }

    @Test
    void fieldIdIsDeterministicFromLegAndCode() {
        UUID expected = UUID.nameUUIDFromBytes(
                "transfer.leg0.flight_number".getBytes(StandardCharsets.UTF_8));
        List<BookingFields.Field> fields = TransferContextualFields.forWays(
                List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.AIRPORT, LocationType.HOTEL)));

        assertThat(fields).anySatisfy(f -> {
            if (f.code().equals("transfer.leg0.flight_number")) {
                assertThat(f.fieldId()).isEqualTo(expected);
            }
        });
    }

    @Test
    void timeFieldsAreDateTimeTyped() {
        List<BookingFields.Field> fields = TransferContextualFields.forWays(
                List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.HOTEL, LocationType.AIRPORT)));

        assertThat(fields).filteredOn(f -> f.code().endsWith("_time"))
                .isNotEmpty()
                .allSatisfy(f -> assertThat(f.type()).isEqualTo(BookingFields.FieldType.DATETIME));
    }
}
