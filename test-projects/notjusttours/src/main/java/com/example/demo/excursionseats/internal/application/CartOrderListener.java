package com.example.demo.excursionseats.internal.application;

import com.example.demo.cart.OrderEvent;
import com.example.demo.catalog.SoldSeatsProvider;
import com.example.demo.excursionseats.internal.domain.SeatReservation;
import com.example.demo.excursionseats.internal.domain.SeatReservationRepository;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Releases an order's payment-window seat reservations when the order can no longer pay: the window
 * elapsed, the gateway said no, or a fresh checkout superseded it. (The PAID path releases per line
 * instead — {@code FulfilmentTripListener} swaps each claim for its trip hold in one transaction.)
 *
 * <p>Idempotent — a redelivered event finds no rows and deletes nothing. A late release is the safe
 * direction: seats stay blocked a few minutes longer than needed, never the reverse. Rows also die by
 * {@code expiresAt} on their own, so this listener is promptness, not correctness.
 */
@Component
class CartOrderListener {

    private final SeatReservationRepository reservations;
    private final ApplicationEventPublisher events;

    CartOrderListener(SeatReservationRepository reservations, ApplicationEventPublisher events) {
        this.reservations = reservations;
        this.events = events;
    }

    @ApplicationModuleListener
    void on(OrderEvent.Expired event) {
        release(event.orderId());
    }

    @ApplicationModuleListener
    void on(OrderEvent.PaymentFailed event) {
        release(event.orderId());
    }

    @ApplicationModuleListener
    void on(OrderEvent.Superseded event) {
        release(event.orderId());
    }

    private void release(UUID orderId) {
        java.util.List<SeatReservation> mine = reservations.findByOrderId(orderId);
        if (mine.isEmpty()) {
            return;
        }
        Set<UUID> touched = new HashSet<>();
        mine.forEach(reservation -> touched.add(reservation.excursionId()));
        reservations.deleteAll(mine);
        // The freed seats reappear on the storefront card — same recompute signal as a cancellation.
        touched.forEach(excursionId -> events.publishEvent(new SoldSeatsProvider.Changed(excursionId)));
    }
}
