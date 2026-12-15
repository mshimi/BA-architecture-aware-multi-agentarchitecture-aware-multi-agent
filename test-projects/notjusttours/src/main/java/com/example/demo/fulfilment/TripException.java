package com.example.demo.fulfilment;

/**
 * The failures a TRIP can answer with.
 *
 * <p>Holds the trip gates the rebuilt actions raise today ({@code TripNotCancellable},
 * {@code TripAlreadyDeparted}, {@code OperationNotAllowed}, {@code PickupNotCancellable},
 * {@code MeetingPointNotChangeable}, {@code DepartureHasPassed}); further guards return as their actions do.
 *
 * <p>Separate from {@link BookingException} because an excursion booking holds exactly one trip for its whole life, so a trip
 * failing is very nearly the booking failing — but only very nearly, and the two are worth telling apart.
 */
public abstract class TripException extends RuntimeException {

    protected TripException(String message) {
        super(message);
    }

    /**
     * The trip cannot be cancelled: it ran, the customer failed to take it, or it was superseded by another.
     *
     * <p>Deliberately not the same answer as "it is already cancelled". Cancelling twice is a caller asking a
     * question whose answer has not changed, and the honest reply is that nothing moved. Cancelling a trip
     * that already happened is a caller who is wrong about the world — silence there would let a booking
     * close itself as cancelled over a trip that was delivered and paid for.
     */
    public static class TripNotCancellable extends TripException {

        public TripNotCancellable(java.util.UUID tripId, Object state) {
            super("trip " + tripId + " cannot be cancelled — it stands at " + state);
        }
    }

    /**
     * The departure day has already passed, so there is nothing ahead to call off.
     *
     * <p>Judged by DAY, not by the departure clock: a trip leaving at 08:00 is still cancellable at 18:00 the
     * same day. What happened that morning is a delivery outcome — it ran, or the customer did not come — and
     * recording it as a cancellation would say the trip never took place, which decides the money the wrong
     * way on both sides. Yesterday's trip is past that point; today's is a judgement somebody can still make.
     */
    public static class TripAlreadyDeparted extends TripException {

        public TripAlreadyDeparted(java.util.UUID tripId, Object departureDate) {
            super("trip " + tripId + " departed on " + departureDate
                    + " — a day that has passed cannot be cancelled");
        }
    }
    /**
     * The operation cannot be applied to this trip as it stands.
     *
     * <p>One type for every operation rather than one each. What they have in common is the shape of the
     * refusal — a value object was asked for a move it does not allow and returned nothing — and the caller
     * that needs to tell them apart reads the message. What differs is which table said no, and that belongs
     * in the table, not in a class hierarchy.
     */
    public static class OperationNotAllowed extends TripException {

        public OperationNotAllowed(java.util.UUID tripId, Object operation, String why) {
            super("trip " + tripId + " cannot take " + operation + " — " + why);
        }
    }

    /**
     * The pickup is part of this excursion and cannot be dropped on its own.
     *
     * <p>Judged by the requirement frozen onto the trip when it was sold, never by what the excursion says
     * today: an operator marking it {@code OPTIONAL} later has not given this customer a right they did not
     * buy. Cancelling the whole trip is still open — what is refused is keeping the excursion while dropping
     * the transport that is part of it.
     */
    public static class PickupNotCancellable extends TripException {

        public PickupNotCancellable(java.util.UUID tripId) {
            super("the pickup on trip " + tripId
                    + " is required by the excursion — it cannot be cancelled on its own");
        }
    }

    /** The meeting point cannot be moved as asked. */
    public static class MeetingPointNotChangeable extends TripException {

        public MeetingPointNotChangeable(java.util.UUID tripId, String why) {
            super("the meeting point of trip " + tripId + " cannot be moved — " + why);
        }
    }

    /**
     * The departure moment is behind us, so the CUSTOMER's window to call the trip off has closed.
     *
     * <p>Narrower than {@link TripAlreadyDeparted} on purpose, because the two gates serve different people:
     * the operator's is the DAY — this morning's trip is still theirs to reconcile tonight — while the
     * customer's self-service ends at the departure itself, the same moment their own view stops offering
     * the action. What happened after departure is a delivery outcome for ops to record, not an agreement
     * the traveller can still undo.
     */
    public static class DepartureHasPassed extends TripException {

        public DepartureHasPassed(java.util.UUID tripId, Object departureAt) {
            super("trip " + tripId + " departed at " + departureAt + " — it can no longer be cancelled");
        }
    }

}
