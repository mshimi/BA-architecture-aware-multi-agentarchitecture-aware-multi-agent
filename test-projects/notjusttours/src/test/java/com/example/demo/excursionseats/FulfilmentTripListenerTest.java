package com.example.demo.excursionseats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.excursionseats.internal.domain.SeatHold;
import com.example.demo.excursionseats.internal.domain.SeatHoldRepository;
import com.example.demo.fulfilment.TripEvent;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Unit tests for the ledger's fulfilment listener: a {@code TripBooked} records exactly one {@code HELD} row
 * (idempotent under event redelivery), a {@code TripCancelled} releases it (idempotent, and silent for trips
 * from before the ledger existed), and every <em>actual</em> ledger change — never a no-op — publishes the
 * catalog's {@code SoldSeatsProvider.Changed} so the live projection recomputes. The listener class is
 * module-internal, so it is reached via reflection — the test asserts the contract, not the wiring.
 */
class FulfilmentTripListenerTest {

    private static final UUID TRIP = UUID.randomUUID();
    private static final UUID BOOKING = UUID.randomUUID();
    private static final UUID EXCURSION = UUID.randomUUID();
    private static final LocalDate DATE = LocalDate.now().plusDays(10);
    private static final Instant AT = Instant.now();

    private SeatHoldRepository holds;
    private com.example.demo.excursionseats.internal.domain.SeatReservationRepository reservations;
    private ApplicationEventPublisher events;
    private Object listener;

    @BeforeEach
    void setUp() throws Exception {
        holds = mock(SeatHoldRepository.class);
        reservations = mock(com.example.demo.excursionseats.internal.domain.SeatReservationRepository.class);
        events = mock(ApplicationEventPublisher.class);
        Class<?> type = Class.forName("com.example.demo.excursionseats.internal.application.FulfilmentTripListener");
        var constructor = type.getDeclaredConstructor(SeatHoldRepository.class,
                com.example.demo.excursionseats.internal.domain.SeatReservationRepository.class,
                ApplicationEventPublisher.class);
        constructor.setAccessible(true);
        listener = constructor.newInstance(holds, reservations, events);
    }

    private void deliver(TripEvent event) throws Exception {
        Method handler = listener.getClass().getDeclaredMethod("on", event.getClass());
        handler.setAccessible(true);
        handler.invoke(listener, event);
    }

    private static final UUID ORDER_ITEM = UUID.randomUUID();

    private static TripEvent.TripBooked booked() {
        return new TripEvent.TripBooked("NJT-1", BOOKING, TRIP, EXCURSION, DATE, "09:00", 2, 1, ORDER_ITEM, AT);
    }

    private static TripEvent.TripCancelled cancelled() {
        return new TripEvent.TripCancelled("NJT-1", BOOKING, TRIP, UUID.randomUUID(), UUID.randomUUID(),
                null, null, null, null, false, false, true,
                UUID.randomUUID(), TripEvent.Role.CUSTOMER, null, AT);
    }

    @Test
    void aBookedTripIsRecordedAsAHeldRowForItsWholeParty() throws Exception {
        when(holds.existsById(TRIP)).thenReturn(false);

        deliver(booked());

        ArgumentCaptor<SeatHold> saved = ArgumentCaptor.forClass(SeatHold.class);
        verify(holds).save(saved.capture());
        SeatHold hold = saved.getValue();
        assertThat(hold.tripId()).isEqualTo(TRIP);
        assertThat(hold.excursionId()).isEqualTo(EXCURSION);
        assertThat(hold.departureDate()).isEqualTo(DATE);
        assertThat(hold.timeSlot()).isEqualTo("09:00");
        assertThat(hold.seats()).isEqualTo(3); // 2 adults + 1 child — every traveller a seat
        assertThat(hold.status()).isEqualTo(SeatHold.Status.HELD);
        verify(events).publishEvent(new SoldSeatsProvider.Changed(EXCURSION));
    }

    @Test
    void aRedeliveredTripBookedIsANoOp() throws Exception {
        when(holds.existsById(TRIP)).thenReturn(true);

        deliver(booked());

        verify(holds, never()).save(any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void anUnaddressableTripIsSkipped() throws Exception {
        deliver(new TripEvent.TripBooked("NJT-1", BOOKING, TRIP, null, DATE, "09:00", 2, 0, ORDER_ITEM, AT));

        verify(holds, never()).save(any());
    }

    @Test
    void theHandoverSwapsTheReservationForTheHoldInOneDelivery() throws Exception {
        when(holds.existsById(TRIP)).thenReturn(false);

        deliver(booked());

        // The payment-window claim this trip was minted from dies as its permanent hold is born.
        verify(reservations).deleteByOrderItem(ORDER_ITEM);
    }

    @Test
    void aPreFieldEventWithoutAnOrderItemStillRecordsTheHold() throws Exception {
        when(holds.existsById(TRIP)).thenReturn(false);

        deliver(new TripEvent.TripBooked("NJT-1", BOOKING, TRIP, EXCURSION, DATE, "09:00", 2, 1, null, AT));

        verify(holds).save(any());
        verify(reservations, never()).deleteByOrderItem(any());
    }

    @Test
    void aCancellationReleasesTheHold() throws Exception {
        SeatHold hold = SeatHold.held(TRIP, BOOKING, "NJT-1", EXCURSION, DATE, "09:00", 3, AT);
        when(holds.findById(TRIP)).thenReturn(Optional.of(hold));

        deliver(cancelled());

        assertThat(hold.status()).isEqualTo(SeatHold.Status.RELEASED);
        verify(holds).save(hold);
        verify(events).publishEvent(new SoldSeatsProvider.Changed(EXCURSION));
    }

    @Test
    void aCancellationOfAnAlreadyReleasedHoldChangesNothing() throws Exception {
        SeatHold hold = SeatHold.held(TRIP, BOOKING, "NJT-1", EXCURSION, DATE, "09:00", 3, AT);
        hold.release(AT);
        when(holds.findById(TRIP)).thenReturn(Optional.of(hold));

        deliver(cancelled());

        verify(holds, never()).save(any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void aCancellationOfAnUnknownTripIsSilent() throws Exception {
        when(holds.findById(TRIP)).thenReturn(Optional.empty());

        deliver(cancelled());

        verify(holds, never()).save(any());
        verify(events, never()).publishEvent(any());
    }
}
