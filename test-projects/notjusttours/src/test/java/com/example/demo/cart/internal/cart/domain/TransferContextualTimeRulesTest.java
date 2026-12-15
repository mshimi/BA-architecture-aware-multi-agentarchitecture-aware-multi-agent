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
 * The cross-field windows for the contextual time fields: arrival/takeoff within [serviceDT, serviceDT+3h],
 * hotel pickup within [takeoff−8h, takeoff), blank/unparseable values skipped, legs matched by code index.
 */
class TransferContextualTimeRulesTest {

    // The way() helper freezes the service time at 2026-08-01 09:00.
    private static final String SERVICE = "2026-08-01T09:00";

    private static PickupSnapshot place(LocationType type) {
        return new PickupSnapshot(UUID.randomUUID(), "slug", new Translated<>(Map.of(Language.ENGLISH, "Place")),
                UUID.randomUUID(), type);
    }

    private static TransferWay way(TransferBreakdown.Leg leg, LocationType start, LocationType target) {
        return way(leg, start, target, LocalDate.of(2026, 8, 1), LocalTime.of(9, 0));
    }

    private static TransferWay way(TransferBreakdown.Leg leg, LocationType start, LocationType target,
            LocalDate date, LocalTime time) {
        return new TransferWay(leg, UUID.randomUUID(), UUID.randomUUID(), place(start), place(target),
                date, time, null, "Start", "Target", null, 90, 24, "Africa/Cairo");
    }

    private static UUID idFor(String code) {
        return UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8));
    }

    /** The contextual fields for {@code ways} with the given {@code code → value} answers applied. */
    private static BookingFields fieldsFor(List<TransferWay> ways, Map<String, String> values) {
        List<BookingFields.AnswerInput> inputs = values.entrySet().stream()
                .map(entry -> new BookingFields.AnswerInput(idFor(entry.getKey()), null, entry.getValue()))
                .toList();
        return new BookingFields(TransferContextualFields.forWays(ways)).withAnswers(inputs);
    }

    private static List<TransferWay> arrivalLeg() {
        return List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.AIRPORT, LocationType.HOTEL));
    }

    private static List<TransferWay> departureLeg() {
        return List.of(way(TransferBreakdown.Leg.OUTBOUND, LocationType.HOTEL, LocationType.AIRPORT));
    }

    // ── arrival / takeoff: [serviceDT, serviceDT + 3h] ─────────────────────────────────────────────

    @Test
    void arrivalAtServiceTimeAndAtThreeHourBoundIsSatisfied() {
        List<TransferWay> ways = arrivalLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_arrival_time", SERVICE)))).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_arrival_time", "2026-08-01T12:00")))).isTrue();
    }

    @Test
    void arrivalBeforeServiceTimeOrPastThreeHoursIsViolated() {
        List<TransferWay> ways = arrivalLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_arrival_time", "2026-08-01T08:59")))).isFalse();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_arrival_time", "2026-08-01T12:01")))).isFalse();
    }

    @Test
    void takeoffFollowsTheSameServiceWindow() {
        List<TransferWay> ways = departureLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_takeoff_time", "2026-08-01T12:00")))).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_takeoff_time", "2026-08-01T08:59")))).isFalse();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_takeoff_time", "2026-08-01T12:01")))).isFalse();
    }

    // ── hotel pickup: [takeoff − 8h, takeoff) ──────────────────────────────────────────────────────

    @Test
    void pickupBeforeTakeoffWithinEightHoursIsSatisfied() {
        List<TransferWay> ways = departureLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways, fieldsFor(ways, Map.of(
                "transfer.leg0.flight_takeoff_time", "2026-08-01T11:00",
                "transfer.leg0.hotel_pickup_time", "2026-08-01T10:59")))).isTrue();
        // Exactly 8 hours before is still allowed (inclusive lower bound).
        assertThat(TransferContextualTimeRules.satisfied(ways, fieldsFor(ways, Map.of(
                "transfer.leg0.flight_takeoff_time", "2026-08-01T11:00",
                "transfer.leg0.hotel_pickup_time", "2026-08-01T03:00")))).isTrue();
    }

    @Test
    void pickupAtOrAfterTakeoffOrMoreThanEightHoursBeforeIsViolated() {
        List<TransferWay> ways = departureLeg();
        // Equal to the takeoff — strict "before" bound.
        assertThat(TransferContextualTimeRules.satisfied(ways, fieldsFor(ways, Map.of(
                "transfer.leg0.flight_takeoff_time", "2026-08-01T11:00",
                "transfer.leg0.hotel_pickup_time", "2026-08-01T11:00")))).isFalse();
        assertThat(TransferContextualTimeRules.satisfied(ways, fieldsFor(ways, Map.of(
                "transfer.leg0.flight_takeoff_time", "2026-08-01T11:00",
                "transfer.leg0.hotel_pickup_time", "2026-08-01T02:59")))).isFalse();
    }

    @Test
    void pickupCheckIsSkippedWhileTakeoffIsBlankOrUnparseable() {
        List<TransferWay> ways = departureLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways, fieldsFor(ways, Map.of(
                "transfer.leg0.hotel_pickup_time", "2026-08-01T10:00")))).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(ways, fieldsFor(ways, Map.of(
                "transfer.leg0.flight_takeoff_time", "not a time",
                "transfer.leg0.hotel_pickup_time", "2026-08-01T10:00")))).isTrue();
    }

    // ── skipping and null tolerance ────────────────────────────────────────────────────────────────

    @Test
    void blankOrUnparseableValuesAreSkipped() {
        List<TransferWay> ways = arrivalLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_arrival_time", " ")))).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_arrival_time", "garbage")))).isTrue();
    }

    @Test
    void nonTimeAndCodelessFieldsAreIgnored() {
        List<TransferWay> ways = arrivalLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg0.flight_number", "XY 123")))).isTrue();
        BookingFields general = new BookingFields(List.of(BookingFields.Field.empty(UUID.randomUUID(), null,
                BookingFields.FieldType.TEXT, null, null, null, List.of(), true,
                BookingFields.Scope.PER_BOOKING, 0, 1, "anything")));
        assertThat(TransferContextualTimeRules.satisfied(ways, general)).isTrue();
    }

    @Test
    void nullOrEmptyInputsAreSatisfied() {
        List<TransferWay> ways = arrivalLeg();
        assertThat(TransferContextualTimeRules.satisfied(ways, null)).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(null, fieldsFor(ways, Map.of()))).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(List.of(), fieldsFor(ways, Map.of()))).isTrue();
    }

    // ── leg correlation ────────────────────────────────────────────────────────────────────────────

    @Test
    void roundTripValidatesEachLegAgainstItsOwnWay() {
        // Outbound arrival leg at 2026-08-01 09:00; return departure leg at 2026-08-05 14:00.
        List<TransferWay> ways = List.of(
                way(TransferBreakdown.Leg.OUTBOUND, LocationType.AIRPORT, LocationType.HOTEL),
                way(TransferBreakdown.Leg.RETURN, LocationType.HOTEL, LocationType.AIRPORT,
                        LocalDate.of(2026, 8, 5), LocalTime.of(14, 0)));

        // In-window for the return way, far outside the outbound way's window — must judge against ways[1].
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg1.flight_takeoff_time", "2026-08-05T15:00")))).isTrue();
        assertThat(TransferContextualTimeRules.satisfied(ways,
                fieldsFor(ways, Map.of("transfer.leg1.flight_takeoff_time", "2026-08-05T13:59")))).isFalse();
    }

    @Test
    void fieldForAMissingLegIsSkipped() {
        // Fields frozen for a round trip, but only the first way is passed — the leg1 value cannot be judged.
        List<TransferWay> roundTrip = List.of(
                way(TransferBreakdown.Leg.OUTBOUND, LocationType.AIRPORT, LocationType.HOTEL),
                way(TransferBreakdown.Leg.RETURN, LocationType.HOTEL, LocationType.AIRPORT));
        BookingFields fields = fieldsFor(roundTrip, Map.of("transfer.leg1.flight_takeoff_time", "2000-01-01T00:00"));

        assertThat(TransferContextualTimeRules.satisfied(roundTrip.subList(0, 1), fields)).isTrue();
    }
}
