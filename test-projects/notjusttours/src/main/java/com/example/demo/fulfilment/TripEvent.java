package com.example.demo.fulfilment;

import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * What this module tells the world about a <strong>trip</strong> — the excursion service inside a booking.
 *
 * <p>Split out from {@link FulfilmentEvent} so a listener can say which layer it cares about. Most consumers
 * want one or the other and not both: seats care that a trip was booked and never that a ride was, review
 * cares that a service ran, and neither wants to switch over a contract carrying the other kind's variants.
 *
 * <p>One Trip is one Booking, so a trip event is nearly always a fact about the whole agreement too — which
 * is exactly why it is worth separating from {@link RideEvent}, where the opposite holds: a transfer booking
 * has several rides and each settles on its own.
 *
 * <p>Sealed: every variant lives here, so a listener switching over the contract is walked to a new event by
 * the compiler. Enums are the contract's own — never the internal domain's types.
 */
public sealed interface TripEvent {

    /** The booking the trip belongs to, by the reference the world knows it under. */
    String reference();


    /** In what capacity an actor moved something. */
    enum Role {
        CUSTOMER,
        ADMIN,
        SUPPLIER,
        SYSTEM
    }

    /**
     * An excursion booking's trip came into being with seats on a concrete departure — the capacity fact
     * beside {@code BookingCreated}'s money fact. Carries exactly what a seat ledger needs: which departure
     * ({@code excursionId} + {@code departureDate} + {@code timeSlot}, the catalog's own addressing) and how
     * many seats the party occupies ({@code adults + children} — every traveller holds a seat).
     * <strong>Reacts:</strong> {@code excursionseats} records the hold; {@link TripCancelled} releases it.
     */
    record TripBooked(String reference, UUID bookingId, UUID tripId,

            /** The excursion as frozen on the trip — the departure's catalog address. */
            UUID excursionId,
            LocalDate departureDate,
            String timeSlot,

            /** The party occupying the seats. */
            int adults,
            int children,

            /**
             * The order line this trip was minted from — what lets the seat ledger swap the line's
             * payment-window reservation for the trip hold in one transaction (no gap, no double count).
             * Null only on events serialized before the field existed.
             */
            UUID orderItemId,

            /** When the trip was minted. */
            Instant at) implements TripEvent {

        /** Every traveller occupies one seat — adults and children alike. */
        public int seats() {
            return adults + children;
        }
    }

    /**
     * The trip's hotel collection time was organised — set for the first time, or corrected. Fired on every
     * successful {@code SetPickupTime}, because what hangs off it must go out again on every correction:
     * the pickup-details mail. {@code pickupAt} is a Hurghada wall time (the departure day at the organised
     * hour), {@code pickupPoint} the place name frozen at sale in every language it was sold in — carried so
     * the mail can print it in the customer's own, null where the trip has no pickup place recorded.
     *
     * <p><strong>Reacts:</strong> {@code email} sends the pickup-details mail.
     */
    record PickupTimeSet(String reference, UUID ownerId, LocalDateTime pickupAt,
            Translated<String> pickupPoint, Instant at) implements TripEvent {
    }

    /**
     * Where the group forms moved — the pier closed, the coach cannot reach the old square. Carries the NEW
     * point in every sold language plus its map address, like {@link PickupTimeSet} carries its place: the
     * mail must be able to print where to go, not just that it changed.
     *
     * <p><strong>Reacts:</strong> {@code email} sends the meeting-point-changed mail. Fires only for trips
     * where the customer actually goes to a meeting point — the aggregate refuses the change outright while
     * a pickup stands, so there is no "collected customer told to walk" case to filter here.
     */
    record MeetingPointChanged(String reference, UUID ownerId, Translated<String> meetingPoint,
            String address, Instant at) implements TripEvent {
    }

    /**
     * The trip ran and the customer was on it — the operator's completion, recorded off the day board.
     *
     * <p>Deliberately the CUSTOMER-facing completion fact, and a small one: the single thing hanging off it
     * today is the review invitation, and an invitation needs who to talk to and the reference they know the
     * trip under — nothing else. (Review <em>registration</em> does not listen here; it pulls through
     * {@code BookingReviewFacts} when the customer opens their review page, so a customer who never gets the
     * mail can still review, and a redelivered event can never open anything twice.)
     *
     * <p><strong>Reacts:</strong> {@code email} sends the "how was your trip?" mail linking to the review page.
     */
    record TripCompleted(String reference, UUID bookingId, UUID ownerId,

            /** When the operator recorded it — not when the trip departed. */
            Instant at) implements TripEvent {
    }

    /**
     * The booking's trip was cancelled — the full settlement, so finance posts straight off the event. One
     * Trip is one Booking, so the whole agreement always closes with it.
     */
    record TripCancelled(

            String reference,
            UUID bookingId,
            UUID tripId,

            /** The customer who owns the booking — for the credit module to know who to credit. */
            UUID ownerId,

            /** The company that was to run it — for finance's supplier rides. */
            UUID supplierId,


            /** What goes back to the customer. */
            Money refundToCustomer,

            /** What stays with us. */
            Money keptFromCustomer,

            /** What the supplier is still owed despite the cancellation. */
            Money supplierOwed,

            /** What the supplier releases. */
            Money supplierReleased,

            /** Whether the supplier bears the customer refund (a chargeback) rather than the platform. */
            boolean refundBorneBySupplier,

            /** Whether the company already holds this booking and so must be told it is off. */
            boolean supplierAlreadyInformed,

            /** Whether the whole agreement closed with this trip. */
            boolean wholeBookingCancelled,

            /** Who cancelled, in what capacity, and why. */
            UUID by,
            Role byRole,
            String note,

            /** When. */
            Instant at) implements TripEvent {
    }
}
