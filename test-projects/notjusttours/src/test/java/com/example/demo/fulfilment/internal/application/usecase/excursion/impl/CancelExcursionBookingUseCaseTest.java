package com.example.demo.fulfilment.internal.application.usecase.excursion.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.fulfilment.BookingException;
import com.example.demo.fulfilment.TripException;
import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.Schedule;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.transfer.Rides;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The customer's own cancellation, end to end through the aggregate: the owner scope, the kind check, the
 * customer's departure-moment gate, and the act itself — recorded as theirs, settled by the frozen ladder,
 * saved so the events (and with them the store credit) actually leave.
 */
class CancelExcursionBookingUseCaseTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-09T10:00:00Z"), ZoneOffset.UTC);
    private static final UUID OWNER = UUID.randomUUID();
    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2026, 9, 8, 9, 0);

    private final BookingRepository bookings = mock(BookingRepository.class);
    private final CancelExcursionBookingUseCase useCase = new CancelExcursionBookingUseCase(bookings, CLOCK);

    private static Trip trip(CustomerState.Status status, LocalDateTime departureAt) {
        return trip(status, departureAt, "Africa/Cairo");
    }

    /** The same trip, running on {@code zoneId} — its wall-clock departure is unchanged, its meaning is not. */
    private static Trip trip(CustomerState.Status status, LocalDateTime departureAt, String zoneId) {
        return Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "sunset-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(status, Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .schedule(Schedule.of(departureAt.toLocalDate(), "09:00", departureAt, zoneId))
                .party(Party.of(2, List.of()))
                .cancellationPolicy(CancellationPolicy.of(UUID.randomUUID(), "Flexible", List.of(
                        CancellationPolicy.Tier.of(UUID.randomUUID(), 48, departureAt.minusHours(48), 100))))
                .totalSales(Sales.of(Currency.USD, new BigDecimal("100.00"), null))
                .totalCost(Cost.of(Currency.USD, new BigDecimal("60.00")))
                .build();
    }

    private static ExcursionBooking booking(Trip trip) {
        return ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CANTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();
    }

    @Test
    void cancelsTheBookingAsTheCustomersOwnActAndSettlesByTheFrozenLadder() {
        Trip trip = trip(CustomerState.Status.CONFIRMED, DEPARTURE);
        ExcursionBooking booking = booking(trip);
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(booking));

        useCase.cancel("BKG-CANTST", OWNER, "  plans changed  ");

        assertThat(booking.isCancelled()).isTrue();
        assertThat(trip.inCustomerState(CustomerState.Status.CANCELLED)).isTrue();
        assertThat(trip.cancellation()).isNotNull();
        assertThat(trip.cancellation().cancelledByRole()).isEqualTo(ActorRole.CUSTOMER);
        assertThat(trip.cancellation().cancelledAt()).isEqualTo(CLOCK.instant());
        // The 100% tier is still open, so nothing is kept: the trip's standing figure sheds to zero.
        assertThat(trip.totalSales().money().amount()).isEqualByComparingTo("0.00");
        // The save is what publishes TripCancelled + CustomerOwedMoney — a cancel without it refunds nobody.
        verify(bookings).save(booking);
    }

    @Test
    void aForeignReferenceAnswersExactlyLikeAMissingOne() {
        ExcursionBooking booking = booking(trip(CustomerState.Status.CONFIRMED, DEPARTURE));
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> useCase.cancel("BKG-CANTST", UUID.randomUUID(), null))
                .isInstanceOf(BookingException.BookingNotFound.class);
        assertThat(booking.isCancelled()).isFalse();
        verify(bookings, never()).save(any());
    }

    @Test
    void aTransferReferenceOnTheExcursionRouteIsMisaddressedNotMissing() {
        TransferBooking transfer = TransferBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CANTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.LIVE)
                .createdAt(CLOCK.instant())
                .payments(List.of())
                .rides(Rides.of(List.of()))
                .build();
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(transfer));

        assertThatThrownBy(() -> useCase.cancel("BKG-CANTST", OWNER, null))
                .isInstanceOf(BookingException.WrongKind.class);
        verify(bookings, never()).save(any());
    }

    @Test
    void theCustomersWindowClosesAtTheDepartureMomentNotTheEndOfItsDay() {
        // Departed two hours ago, but still today: the operator's day-based gate would allow this — the
        // customer's must not, because their own view stopped offering the action at departure.
        LocalDateTime now = BusinessTime.now(CLOCK);
        Trip departed = trip(CustomerState.Status.CONFIRMED, now.minusHours(2));
        ExcursionBooking booking = booking(departed);
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> useCase.cancel("BKG-CANTST", OWNER, null))
                .isInstanceOf(TripException.DepartureHasPassed.class);
        assertThat(booking.isCancelled()).isFalse();
        verify(bookings, never()).save(any());
    }

    /**
     * The whole point of freezing a zone, stated as a single instant that answers differently in two places.
     *
     * <p>The clock reads 10:00Z. A trip whose wall-clock departure is 11:00 has <em>already left</em> in Cairo
     * (13:00 local, two hours ago) but is still an hour away in Reykjavik (10:00 local). Same booking, same
     * moment, opposite answers — and before this change both would have been judged on Cairo's clock, so the
     * Reykjavik customer would have been refused a cancellation they were entitled to.
     */
    @Test
    void theDepartureGateIsJudgedInTheBookingsOwnZoneNotTheBusinesss() {
        LocalDateTime elevenLocal = LocalDateTime.of(2026, 8, 9, 11, 0);

        // Cairo is UTC+3 in August: 10:00Z is 13:00 local, so an 11:00 departure is two hours gone.
        ExcursionBooking inCairo = booking(trip(CustomerState.Status.CONFIRMED, elevenLocal, "Africa/Cairo"));
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(inCairo));
        assertThatThrownBy(() -> useCase.cancel("BKG-CANTST", OWNER, null))
                .isInstanceOf(TripException.DepartureHasPassed.class);
        assertThat(inCairo.isCancelled()).isFalse();

        // Reykjavik never leaves UTC: 10:00Z is 10:00 local, so the same departure is still an hour away.
        ExcursionBooking inReykjavik =
                booking(trip(CustomerState.Status.CONFIRMED, elevenLocal, "Atlantic/Reykjavik"));
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(inReykjavik));

        useCase.cancel("BKG-CANTST", OWNER, null);

        assertThat(inReykjavik.isCancelled()).isTrue();
        verify(bookings).save(inReykjavik);
    }

    /**
     * A booking sold before zones existed carries none, and must behave exactly as it always did — on the
     * business's own clock. This is the regression guard for every row already in the database.
     */
    @Test
    void aBookingWithNoFrozenZoneStillReadsTheBusinessClock() {
        LocalDateTime departedTwoHoursAgo = BusinessTime.now(CLOCK).minusHours(2);
        ExcursionBooking booking = booking(trip(CustomerState.Status.CONFIRMED, departedTwoHoursAgo, null));
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> useCase.cancel("BKG-CANTST", OWNER, null))
                .isInstanceOf(TripException.DepartureHasPassed.class);
        verify(bookings, never()).save(any());
    }

    @Test
    void cancellingTwiceChangesNothingAndRefusesNothing() {
        Trip trip = trip(CustomerState.Status.CANCELLED, DEPARTURE);
        ExcursionBooking booking = ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of("BKG-CANTST"))
                .ownerId(OWNER)
                .agreementStatus(AgreementStatus.CANCELLED)
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build();
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(booking));

        useCase.cancel("BKG-CANTST", OWNER, null);

        // The first answer stands: no new record, no second refund — and the 204 the client sees is honest.
        assertThat(trip.cancellation()).isNull();
        verify(bookings).save(booking);
    }

    @Test
    void aCompletedTripRefusesTheCancellation() {
        ExcursionBooking booking = booking(trip(CustomerState.Status.COMPLETED, DEPARTURE));
        when(bookings.findByReference("BKG-CANTST")).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> useCase.cancel("BKG-CANTST", OWNER, null))
                .isInstanceOf(TripException.TripNotCancellable.class);
        verify(bookings, never()).save(any());
    }
}
