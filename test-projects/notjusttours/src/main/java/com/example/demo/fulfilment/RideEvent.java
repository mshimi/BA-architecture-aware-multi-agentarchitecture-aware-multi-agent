package com.example.demo.fulfilment;

import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * What happens to one drive, published for anything outside fulfilment that cares.
 *
 * <p>The distinction that makes this its own interface rather than trip's twin: a transfer booking has several
 * rides, each settling with its own company in its own currency, so a ride event always names the ride and
 * never speaks for the booking. A trip event can, because one trip IS its booking.
 */
public sealed interface RideEvent {

    /** Which capacity the person who acted was in. */
    enum Role {
        CUSTOMER,
        ADMIN,
        SUPPLIER,
        SYSTEM
    }

    /**
     * One drive's collection time was organised — set for the first time, or corrected. The ride's own
     * fact (a booking's other rides keep their own times); {@code pickupAt} is the ride's day at the
     * organised hour, {@code pickupPoint} the frozen from-place name in every language it was sold in.
     *
     * <p><strong>Reacts:</strong> {@code email} sends the pickup-details mail.
     */
    record PickupTimeSet(String reference, UUID rideId, UUID ownerId, LocalDateTime pickupAt,
            Translated<String> pickupPoint, Instant at) implements RideEvent {
    }

    /**
     * The flight on an airport ride was restated — a new number, a new time, perhaps a new airport on the far
     * end. The pickup time is deliberately untouched by the change itself; re-timing the collection is ops'
     * own act.
     *
     * <p><strong>Reacts:</strong> {@code adminnotification} raises the ops alert — a moved flight is exactly
     * when the pickup may need re-timing, and the alert is what keeps that from depending on whoever typed
     * the change remembering.
     */
    record FlightChanged(String reference, UUID rideId, UUID ownerId, Instant at) implements RideEvent {
    }

    /**
     * The ride's booking form was restated in one submit — several answers at once, all-or-nothing.
     *
     * <p><strong>Nothing reacts yet</strong> — the manifest-refresh hook; the answers themselves are not
     * carried (personal data — the booking is the record).
     */
    record BookingFormChanged(String reference, UUID rideId, UUID ownerId, Instant at) implements RideEvent {
    }

    /**
     * A drive ran and the customer was on it — the transfer twin of {@code TripEvent.TripCompleted},
     * which fired for a year while a completed ride stayed silent.
     *
     * <p><strong>Reacts: the email module</strong> — the same review invitation the trip twin gets, since
     * {@code BookingReviewFacts.transferSubject} gave the review page a transfer subject to open. Per-leg
     * granularity is deliberate: a round trip mails once per completed leg, because each mail is actionable
     * at its moment (the return may run days later — or never). No {@code BOOKING_UPDATE} push, matching
     * the trip twin; a push for both kinds is a notification-center follow-up.
     */
    record RideCompleted(String reference, UUID bookingId, UUID rideId, UUID ownerId,

            /** When the operator recorded it — not when the drive ran. */
            Instant at) implements RideEvent {
    }

    /**
     * A drive was called off — the full settlement, so a listener posts straight off the event.
     *
     * <p>{@code wholeBookingCancelled} is the fact a listener cannot work out for itself: one ride of three
     * being cancelled and the whole booking coming apart look identical from here, and they are not the same
     * thing to a customer, to finance, or to the company that was going to drive.
     */
    record RideCancelled(

            String reference,
            UUID bookingId,
            UUID rideId,

            /** The customer who owns the booking — for the credit module to know who to credit. */
            UUID ownerId,

            /** The company that was to drive it. */
            UUID supplierId,

            /** What goes back to the customer. */
            Money refundToCustomer,

            /** What stays with us. */
            Money keptFromCustomer,

            /** What the company is still owed despite the cancellation. */
            Money supplierOwed,

            /** What the company releases. */
            Money supplierReleased,

            /** Whether the company already holds this booking and so must be told it is off. */
            boolean supplierAlreadyInformed,

            /** Whether every other ride went with it. */
            boolean wholeBookingCancelled,

            UUID by,
            Role byRole,
            String note,

            Instant at) implements RideEvent {
    }
}
