package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.TransferWay;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.Party;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The transfer item's derived field-completeness: per-field validity AND the contextual time windows
 * ({@link TransferContextualTimeRules}) — recomputed on every fill and at the {@code bookingComplete()} pay gate.
 */
class TransferCartItemTest {

    private static PickupSnapshot place(LocationType type) {
        return new PickupSnapshot(UUID.randomUUID(), "slug", new Translated<>(Map.of(Language.ENGLISH, "Place")),
                UUID.randomUUID(), type);
    }

    /** A hotel → airport departure leg with the service time frozen at 2026-08-01 09:00. */
    private static TransferWay departureWay() {
        return new TransferWay(TransferBreakdown.Leg.OUTBOUND, UUID.randomUUID(), UUID.randomUUID(),
                place(LocationType.HOTEL), place(LocationType.AIRPORT),
                LocalDate.of(2026, 8, 1), LocalTime.of(9, 0), null, "Start", "Target", null, 90, 24, "Africa/Cairo");
    }

    private static TransferCartItem item() {
        List<TransferWay> ways = List.of(departureWay());
        BookingFields fields = new BookingFields(TransferContextualFields.forWays(ways));
        List<TransferBreakdown.WayNet> nets = List.of(new TransferBreakdown.WayNet(
                TransferBreakdown.Leg.OUTBOUND, Money.of(new BigDecimal("50"), Currency.USD), BigDecimal.TEN));
        return TransferCartItem.create(UUID.randomUUID(), OwnerType.CUSTOMER, UUID.randomUUID(),
                Party.of(2, List.of()), 30, ways, nets, fields, java.time.Instant.now());
    }

    private static BookingFields.AnswerInput answer(String code, String value) {
        UUID id = UUID.nameUUIDFromBytes(code.getBytes(StandardCharsets.UTF_8));
        return new BookingFields.AnswerInput(id, null, value);
    }

    /** All five required departure-leg fields with in-window times (takeoff +2h, pickup 1h before takeoff). */
    private static List<BookingFields.AnswerInput> validAnswers() {
        return List.of(
                answer("transfer.leg0.destination_airport", "Antalya (AYT)"),
                answer("transfer.leg0.flight_number", "XY 123"),
                answer("transfer.leg0.room_number", "214"),
                answer("transfer.leg0.flight_takeoff_time", "2026-08-01T11:00"),
                answer("transfer.leg0.hotel_pickup_time", "2026-08-01T10:00"));
    }

    @Test
    void inWindowAnswersCompleteTheItem() {
        TransferCartItem item = item();
        assertThat(item.bookingComplete()).isFalse(); // required fields empty

        item.fillBookingFields(validAnswers());

        assertThat(item.getTransferFieldsComplete()).isTrue();
        assertThat(item.bookingComplete()).isTrue();
    }

    @Test
    void outOfWindowTakeoffBlocksCompletenessDespiteTypeValidity() {
        TransferCartItem item = item();
        item.fillBookingFields(validAnswers());
        // Type-valid but past the 3-hour window after the 09:00 service time.
        item.fillBookingFields(List.of(answer("transfer.leg0.flight_takeoff_time", "2026-08-01T13:00")));

        assertThat(item.getTransferFieldsComplete()).isFalse();
        assertThat(item.bookingComplete()).isFalse();

        // Back inside the window (and the pickup window still holds) — complete again.
        item.fillBookingFields(List.of(answer("transfer.leg0.flight_takeoff_time", "2026-08-01T11:30")));
        assertThat(item.bookingComplete()).isTrue();
    }

    @Test
    void pickupAfterTakeoffBlocksCompleteness() {
        TransferCartItem item = item();
        item.fillBookingFields(validAnswers());
        item.fillBookingFields(List.of(answer("transfer.leg0.hotel_pickup_time", "2026-08-01T11:30")));

        assertThat(item.bookingComplete()).isFalse();
    }
}
