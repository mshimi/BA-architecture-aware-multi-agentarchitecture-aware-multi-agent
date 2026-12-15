package com.example.demo.excursionseats.internal.application;

import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.excursionseats.internal.domain.SeatHold;
import com.example.demo.excursionseats.internal.domain.SeatHoldRepository;
import com.example.demo.fulfilment.TripEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Feeds the ledger from fulfilment's facts: a {@code TripBooked} records the hold, a {@code TripCancelled}
 * releases it. Both handlers are idempotent — modulith redelivers events after a crash, so "already recorded"
 * and "already released" are normal outcomes, not errors:
 *
 * <ul>
 *   <li>record: the trip id is the row's primary key; if the row exists the event was already consumed.</li>
 *   <li>release: {@link SeatHold#release} no-ops on a released row; a hold that was never recorded (a trip
 *       from before this module existed) is silently skipped — there is nothing to give back.</li>
 * </ul>
 *
 * <p>Whenever a count actually moves, a {@link SoldSeatsProvider.Changed} rides the same transaction — the
 * catalog's live projection bakes availability into its materialised card (from-price, sellable dates), so it
 * recomputes off that signal. Published only on a real change: a redelivered no-op must not trigger recomputes.
 */
@Component
class FulfilmentTripListener {

    private final SeatHoldRepository holds;
    private final com.example.demo.excursionseats.internal.domain.SeatReservationRepository reservations;
    private final ApplicationEventPublisher events;

    FulfilmentTripListener(SeatHoldRepository holds,
            com.example.demo.excursionseats.internal.domain.SeatReservationRepository reservations,
            ApplicationEventPublisher events) {
        this.holds = holds;
        this.reservations = reservations;
        this.events = events;
    }

    @ApplicationModuleListener
    void on(TripEvent.TripBooked event) {
        if (event.excursionId() == null || event.departureDate() == null || event.timeSlot() == null) {
            return; // an unaddressable departure cannot be counted — nothing to hold seats against
        }
        if (holds.existsById(event.tripId())) {
            return; // redelivery — the hold already stands
        }
        holds.save(SeatHold.held(event.tripId(), event.bookingId(), event.reference(), event.excursionId(),
                event.departureDate(), event.timeSlot(), event.seats(), event.at()));
        // The handover (docs/features/seat-reservation.md): the payment-window reservation this trip was
        // minted from dies in the SAME transaction its permanent hold is born — counts never dip and never
        // double past this commit. A null orderItemId (pre-field events) or an already-expired claim skips.
        if (event.orderItemId() != null) {
            reservations.deleteByOrderItem(event.orderItemId());
        }
        events.publishEvent(new SoldSeatsProvider.Changed(event.excursionId()));
    }

    @ApplicationModuleListener
    void on(TripEvent.TripCancelled event) {
        holds.findById(event.tripId()).ifPresent(hold -> {
            if (hold.release(event.at())) {
                holds.save(hold);
                events.publishEvent(new SoldSeatsProvider.Changed(hold.excursionId()));
            }
        });
    }
}
