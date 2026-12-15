package com.example.demo.fulfilment;

import java.util.UUID;

/**
 * The fulfilment module's public port — what another module may ask fulfilment to do, as a call rather than
 * an event. Called by finance and review (one-directional dependencies {@code finance → fulfilment} and
 * {@code review → fulfilment}; the facts flow back the other way as {@link FulfilmentEvent}s, so no cycle).
 */
public interface FulfilmentGateway {

    /**
     * Freeze a booking because its supplier money is about to move — from here on nothing may change under
     * figures already being paid out.
     *
     * <p>Only a {@code CLOSED} booking can be frozen for payment: closed is what made the figures final, and
     * paying against anything less would send money for numbers still in play. Refused with
     * {@link BookingException.StatusChangeNotAllowed} otherwise — deliberately synchronous, so the caller's
     * transaction fails before any money moves.
     */
    void blockForPayment(String bookingReference, UUID operatorId);

    /**
     * Stamp "the customer has reviewed this booking, overall {@code overallRating}" onto its excursion trip.
     *
     * <p>Idempotent — the first write wins, a later call changes nothing (a review is submit-once, so a
     * second stamp is a redelivery). An unknown or non-excursion reference is a deliberate no-op: the review
     * row is the truth and this stamp merely derived, so a fulfilment mismatch must never fail the
     * customer's submit. Synchronous, joining the caller's transaction.
     */
    void recordExcursionReviewed(String bookingReference, int overallRating);
}
