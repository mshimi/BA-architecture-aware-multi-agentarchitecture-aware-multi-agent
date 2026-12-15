package com.example.demo.fulfilment;

/**
 * The failures a BOOKING can answer with — the agreement itself and anything that holds for every kind.
 *
 * <p>Holds the gates the rebuilt actions raise today ({@code BookingNotFound}, {@code StatusChangeNotAllowed},
 * {@code OperationalChangesNotAllowed}, {@code WrongKind}, {@code InvalidCancellationTerms}); the seventeen
 * kinds the old {@code FulfilmentException} carried were removed with the old mutations and come back only as
 * their actions do. (The "empty for now" note this javadoc kept while the variants accumulated is gone —
 * doc-drift finding, 2026-09-05.)
 *
 * <p>One of three roots, split along the same seam as the domain — {@link TripException} for what can go wrong
 * with an excursion's trip, {@link RideException} for a transfer's rides. They are siblings, not a hierarchy:
 * a trip failing says nothing about the booking above it, and the web layer is expected to map each root on its
 * own terms rather than flatten all three into one status.
 */
public abstract class BookingException extends RuntimeException {

    protected BookingException(String message) {
        super(message);
    }

    public static class BookingNotFound extends BookingException {
        public BookingNotFound(String bookingReference) {
            super("Booking " + bookingReference + " not found");
        }

        public BookingNotFound(String bookingReference, String message) {
            super(
                    bookingReference + " not found: " + message
            );
        }
    }

    /**
     * The booking is {@code CLOSED} or {@code BLOCKED}, and nothing operational may move on it.
     *
     * <p>Not the same refusal as a cancelled agreement, which is why it is an exception and that is a quiet
     * return. This one is temporary and about the work: a closed booking ran its course, a blocked one was
     * frozen by hand, and reopening reverses either. Whoever hits this asked at the wrong moment, not for the
     * wrong thing.
     */
    /**
     * The booking cannot move to the asked-for state from where it stands.
     *
     * <p>One type for all three moves rather than one each: they refuse for the same reason — the booking is
     * somewhere the move does not start from — and a caller that has to distinguish them can read the states
     * off the message. What differs between them is only which states are legal, and that belongs in the kind
     * that knows, not in the exception hierarchy.
     */
    public static class StatusChangeNotAllowed extends BookingException {

        public StatusChangeNotAllowed(String bookingReference, Object from, Object to, String why) {
            super("booking " + bookingReference + " cannot go from " + from + " to " + to + " — " + why);
        }
    }

    public static class OperationalChangesNotAllowed extends BookingException {

        public OperationalChangesNotAllowed(String bookingReference, Object state) {
            super("booking " + bookingReference + " is " + state
                    + " — operational changes are not allowed");
        }
    }

    /**
     * The reference names a real booking of another kind — the caller addressed the wrong controller.
     *
     * <p>Its own refusal rather than a 404: the booking exists and is the caller's, so "not found" would be a
     * lie that sends them hunting for a typo. What went wrong is the route, and the fix is the other one.
     */
    public static class WrongKind extends BookingException {

        public WrongKind(String bookingReference, Object expected, Object actual) {
            super("booking " + bookingReference + " is a " + actual + " booking, not " + expected
                    + " — use the " + actual + " routes");
        }
    }

    /**
     * An admin cancellation's decided money does not fit the booking it is aimed at — a refund above what
     * was paid, a figure in the wrong currency, an exact amount against several services at once. The ask
     * itself is wrong, not the moment, which is what separates this from the gate refusals.
     */
    public static class InvalidCancellationTerms extends BookingException {

        public InvalidCancellationTerms(String bookingReference, String why) {
            super("cancellation terms for booking " + bookingReference + " refused — " + why);
        }
    }

}
