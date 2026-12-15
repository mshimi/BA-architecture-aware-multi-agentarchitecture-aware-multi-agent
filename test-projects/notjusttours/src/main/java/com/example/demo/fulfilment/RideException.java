package com.example.demo.fulfilment;

/**
 * The failures a RIDE can answer with.
 *
 * <p>Holds the ride gates the rebuilt actions raise today ({@code OperationNotAllowed},
 * {@code RideNotCancellable}, {@code RideAlreadyDriven}); further guards return as their actions do.
 *
 * <p>Separate from {@link BookingException} because a transfer booking holds several rides that each settle with their own company,
 * so one ride failing routinely leaves the rest of the booking standing.
 */
public abstract class RideException extends RuntimeException {

    protected RideException(String message) {
        super(message);
    }
    /**
     * The operation cannot be applied to this ride as it stands.
     *
     * <p>One type for every operation rather than one each. What they have in common is the shape of the
     * refusal — a value object was asked for a move it does not allow and returned nothing — and the caller
     * that needs to tell them apart reads the message. What differs is which table said no, and that belongs
     * in the table, not in a class hierarchy.
     */
    public static class OperationNotAllowed extends RideException {

        public OperationNotAllowed(java.util.UUID rideId, Object operation, String why) {
            super("ride " + rideId + " cannot take " + operation + " — " + why);
        }
    }

    /** The customer no longer holds it — it was driven, missed, already called off, or replaced. */
    public static class RideNotCancellable extends RideException {

        public RideNotCancellable(java.util.UUID rideId, Object state) {
            super("ride " + rideId + " cannot be cancelled — it stands at " + state);
        }
    }

    /**
     * The day of the drive has passed, so there is nothing ahead to call off.
     *
     * <p>By DAY, not by the pickup clock — the same rule a trip is judged by, and for the same reason: what
     * happened this morning is a delivery outcome to record, not an agreement to undo.
     */
    public static class RideAlreadyDriven extends RideException {

        public RideAlreadyDriven(java.util.UUID rideId, Object date) {
            super("ride " + rideId + " was driven on " + date + " — a day that has passed cannot be cancelled");
        }
    }

}
