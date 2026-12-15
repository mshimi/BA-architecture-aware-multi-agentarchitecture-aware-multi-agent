package com.example.demo.catalog.internal.domain.commercials;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A booking cannot be quoted as requested. Distinct from a successful quote: this is a request the pricing rules
 * refuse, carrying the specific reason so the caller can tell the guest exactly why — a required-transfer booking
 * with no pickup area, or an unbookable / unpriceable departure (bad start time, no departure that day, stop-sale,
 * not yet released, sold out, no price). Thrown by {@link ExcursionCommercials#bookingQuote}; each reason is mapped
 * to an HTTP status by the web layer.
 */
public abstract sealed class BookingQuotationException extends RuntimeException {

    protected BookingQuotationException(String message) {
        super(message);
    }

    /**
     * Transfer is {@code REQUIRED} for the excursion but the request carried no pickup area — the transfer is
     * part of the product, so the booking cannot be priced without choosing where to be picked up.
     */
    public static final class TransferAreaRequired extends BookingQuotationException {

        private final UUID excursionId;

        public TransferAreaRequired(UUID excursionId) {
            super("a pickup area is required: transfer is mandatory for excursion " + excursionId);
            this.excursionId = excursionId;
        }

        public UUID excursionId() {
            return excursionId;
        }
    }

    /**
     * The party does not fit the excursion's allowed size ({@code minPax..maxPax}) — a Super-Safari that runs
     * from 2 people refuses a solo booking, a 10-rider ranch refuses a party of 12, regardless of seats.
     */
    public static final class PartyOutsidePaxRange extends BookingQuotationException {

        private final int pax;
        private final int minPax;
        private final Integer maxPax;

        public PartyOutsidePaxRange(int pax, int minPax, Integer maxPax) {
            super("a party of " + pax + " is outside the excursion's allowed size ("
                    + minPax + (maxPax == null ? "+" : "–" + maxPax) + ")");
            this.pax = pax;
            this.minPax = minPax;
            this.maxPax = maxPax;
        }

        public int pax() {
            return pax;
        }

        public int minPax() {
            return minPax;
        }

        public Integer maxPax() {
            return maxPax;
        }
    }

    /**
     * The party carries children the excursion does not admit — children are not allowed at all (an adults-only
     * charter), or an age is below the excursion's minimum admission age. The offending ages are carried so the
     * caller can say exactly which traveller does not fit.
     */
    public static final class ChildrenNotAdmitted extends BookingQuotationException {

        private final List<Integer> ages;
        private final boolean childrenAllowed;
        private final Integer minAge;

        public ChildrenNotAdmitted(List<Integer> ages, boolean childrenAllowed, Integer minAge) {
            super(childrenAllowed
                    ? "children aged " + ages + " are below the excursion's minimum age of " + minAge
                    : "the excursion does not admit children (ages " + ages + " requested)");
            this.ages = List.copyOf(ages);
            this.childrenAllowed = childrenAllowed;
            this.minAge = minAge;
        }

        public List<Integer> ages() {
            return ages;
        }

        public boolean childrenAllowed() {
            return childrenAllowed;
        }

        public Integer minAge() {
            return minAge;
        }
    }

    /** A departure-level reason a booking cannot be quoted — carries the requested departure date + start time. */
    public abstract static sealed class DepartureUnavailable extends BookingQuotationException {

        private final LocalDate departureDate;
        private final String startTime;

        protected DepartureUnavailable(String message, LocalDate departureDate, String startTime) {
            super(message);
            this.departureDate = departureDate;
            this.startTime = startTime;
        }

        public LocalDate departureDate() {
            return departureDate;
        }

        public String startTime() {
            return startTime;
        }
    }

    /** The start time is not a valid {@code HH:mm} time (a malformed request). */
    public static final class InvalidStartTime extends DepartureUnavailable {

        public InvalidStartTime(LocalDate departureDate, String startTime) {
            super("the start time '" + startTime + "' is not a valid HH:mm time", departureDate, startTime);
        }
    }

    /** No active schedule runs a departure at this start time on this date (no trip / wrong start time). */
    public static final class DepartureNotOffered extends DepartureUnavailable {

        public DepartureNotOffered(LocalDate departureDate, String startTime) {
            super("no departure runs on " + departureDate + " at " + startTime, departureDate, startTime);
        }
    }

    /** The departure is produced but closed by a stop-sale. */
    public static final class StopSaled extends DepartureUnavailable {

        public StopSaled(LocalDate departureDate, String startTime) {
            super("the departure on " + departureDate + " at " + startTime + " is closed (stop-sale)",
                    departureDate, startTime);
        }
    }

    /** The departure is produced but its release / booking window has not opened yet (not yet bookable). */
    public static final class WithinReleaseWindow extends DepartureUnavailable {

        public WithinReleaseWindow(LocalDate departureDate, String startTime) {
            super("the departure on " + departureDate + " at " + startTime + " is not yet open for booking",
                    departureDate, startTime);
        }
    }

    /**
     * The departure is bookable but cannot seat the whole party — the requested pax exceeds the seats available.
     *
     * <p>Measured against what is left of the produced supply once already-sold seats (the {@code excursionseats}
     * ledger, via {@link SoldSeats}) are subtracted — so this fires both when the party outsizes the departure's
     * capacity and when earlier bookings have taken the seats.
     */
    public static final class NoAvailability extends DepartureUnavailable {

        private final int requestedPax;
        private final int availableSeats;

        public NoAvailability(LocalDate departureDate, String startTime, int requestedPax, int availableSeats) {
            super("the departure on " + departureDate + " at " + startTime + " has " + availableSeats
                    + " seat(s) available but " + requestedPax + " were requested", departureDate, startTime);
            this.requestedPax = requestedPax;
            this.availableSeats = availableSeats;
        }

        public int requestedPax() {
            return requestedPax;
        }

        public int availableSeats() {
            return availableSeats;
        }
    }

    /** The departure is bookable but no price rule prices this party on this date (no applicable price). */
    public static final class NotPriced extends DepartureUnavailable {

        public NotPriced(LocalDate departureDate, String startTime) {
            super("no price is available for the departure on " + departureDate + " at " + startTime,
                    departureDate, startTime);
        }
    }
}