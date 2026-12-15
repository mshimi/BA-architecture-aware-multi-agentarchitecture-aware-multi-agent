package com.example.demo.fulfilment.internal.application.usecase.transfer;

import java.util.UUID;

/**
 * The customer calls their own transfer booking off — whole, or one leg of it.
 *
 * <p>Kind-shaped like {@code excursion.CancelExcursionBooking}, and two verbs on one interface because a
 * transfer is rides: the return can fall while the outbound stands, so the leg action addresses one ride and
 * the whole-booking action closes everything still standing at once — each refunded by its own frozen ladder,
 * in its own company's currency.
 *
 * <p>The customer's gates, on top of the domain's day-based ones:
 * <ul>
 *   <li><strong>Owner-scoped.</strong> A foreign reference answers exactly like a missing one.</li>
 *   <li><strong>The window is the ride's own moment.</strong> Their view stops offering the action at the
 *       collection time (or the landing an airport pickup meets), and the write refuses what the view stopped
 *       offering — the office may still record a same-day cancellation; the traveller may not.</li>
 *   <li><strong>The money is never theirs to name</strong> — computed server-side from each ride's frozen
 *       ladder; the request carries at most a note.</li>
 * </ul>
 *
 * <p>Idempotent like the excursion side: cancelling what is already cancelled changes nothing and refuses
 * nothing — the first answer stands.
 */
public interface CancelTransferBooking {

    /**
     * Cancel the whole transfer booking — every ride still standing falls together.
     *
     * @param bookingReference the {@code BKG-XXXXXX} reference the customer knows the booking by
     * @param customerId       the signed-in customer — the owner scope, and who the record says acted
     * @param note             the customer's own words, optional
     */
    void cancel(String bookingReference, UUID customerId, String note);

    /**
     * Cancel ONE ride; the other leg (if any) stands untouched.
     *
     * @return whether anything was called off — {@code false} means that ride was already cancelled
     */
    boolean cancelRide(String bookingReference, UUID rideId, UUID customerId, String note);
}
