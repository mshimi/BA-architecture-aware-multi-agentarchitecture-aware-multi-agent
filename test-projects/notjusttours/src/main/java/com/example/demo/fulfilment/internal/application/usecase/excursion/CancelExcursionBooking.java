package com.example.demo.fulfilment.internal.application.usecase.excursion;

import java.util.UUID;

/**
 * The customer calls their own excursion booking off.
 *
 * <p>Kind-shaped on purpose (see this package's doc): one trip is one booking, so cancelling the trip IS
 * cancelling the booking, and the refund settles by the policy frozen onto that trip at sale. The kind-blind
 * {@code booking.CancelBooking} is the operator's surface; this one carries the customer's own gates:
 *
 * <ul>
 *   <li><strong>Owner-scoped.</strong> A reference that is not this customer's answers exactly like one that
 *       does not exist — the endpoint must not be usable to probe which references are real.</li>
 *   <li><strong>The window is the departure moment.</strong> The operator may still record a same-day
 *       cancellation after the boat has left (reconciling the day is their job); the customer may not — their
 *       view stops offering the action at departure, and the write refuses what the view stopped offering.</li>
 *   <li><strong>The money is never the customer's to name.</strong> The refund comes out of the frozen
 *       ladder at the moment of asking, computed server-side — the request carries at most a note.</li>
 * </ul>
 *
 * <p>Idempotent: cancelling a booking that is already cancelled changes nothing and refuses nothing — the
 * first answer stands.
 */
public interface CancelExcursionBooking {

    /**
     * Cancel the excursion booking known by {@code bookingReference}, as {@code customerId}.
     *
     * @param bookingReference the {@code BKG-XXXXXX} reference the customer knows the booking by
     * @param customerId       the signed-in customer — the owner scope, and who the record says acted
     * @param note             the customer's own words, optional; kept for the ops team, never required
     */
    void cancel(String bookingReference, UUID customerId, String note);

    /**
     * Cancel ONLY the hotel pickup — the trip stands and the customer makes their own way to the meeting
     * point. Same owner scope and same departure-moment gate as the whole cancellation; the domain refuses a
     * pickup that was sold {@code REQUIRED} (cancelling the whole booking is then still open), and quietly
     * does nothing when none was bought or it is already cancelled.
     *
     * @return whether anything was called off — {@code false} is the quiet case, not an error
     */
    boolean cancelPickup(String bookingReference, UUID customerId);
}
