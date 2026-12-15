package com.example.demo.catalog.internal.domain.commercials;

import java.util.UUID;

/**
 * The domain exceptions raised by the {@code commercials} subdomain (pricing / offers / schedules) when a
 * business or validation invariant is violated. A sealed hierarchy (all permitted subtypes live in this file),
 * so the commercials controller can exhaustively map each failure onto an HTTP response.
 *
 * <p>Unchecked (extends {@link RuntimeException}) so value objects' compact constructors and factories can
 * throw it without polluting every signature. It is the commercials-side counterpart of
 * {@link com.example.demo.catalog.internal.domain.excursion.ExcursionException} — kept separate because the
 * commercials aggregate is assembled and mutated independently of the {@code Excursion} aggregate.
 */
public abstract sealed class CommercialsException extends RuntimeException {

    protected CommercialsException(String message) {
        super(message);
    }

    /**
     * No excursion — and therefore no commercials aggregate — exists for the given id. The commercials-side
     * counterpart of {@link com.example.demo.catalog.internal.domain.excursion.ExcursionException.ExcursionNotFound},
     * raised when a management command targets an excursion that is not there.
     */
    public static final class CommercialsNotFound extends CommercialsException {
        public CommercialsNotFound(UUID excursionId) {
            super("commercials not found for excursion: " + excursionId);
        }
    }

    /** A price rule (or one of its windows / brackets / start times) was invalid. */
    public static final class InvalidPriceRule extends CommercialsException {
        public InvalidPriceRule(String message) {
            super(message);
        }
    }

    /** No price rule with the given id is attached to the excursion. */
    public static final class PriceRuleNotFound extends CommercialsException {
        public PriceRuleNotFound(UUID id) {
            super("price rule not found: " + id);
        }
    }

    /** No active price rule can price the quote request on that date / slot for that party. */
    public static final class NoApplicablePrice extends CommercialsException {
        public NoApplicablePrice() {
            super("no active price rule can price this request");
        }
    }

    /** The commercial config was invalid (e.g. a negative markup). */
    public static final class InvalidCommercialConfig extends CommercialsException {
        public InvalidCommercialConfig(String message) {
            super(message);
        }
    }

    /** A schedule (or one of its pattern / season / capacity / window parts) was invalid. */
    public static final class InvalidSchedule extends CommercialsException {
        public InvalidSchedule(String message) {
            super(message);
        }
    }

    /** No schedule with the given id is attached to the excursion. */
    public static final class ScheduleNotFound extends CommercialsException {
        public ScheduleNotFound(UUID id) {
            super("schedule not found: " + id);
        }
    }

    /** A stop-sale was invalid (no dates, a blank reason, or a malformed slot). */
    public static final class InvalidStopSale extends CommercialsException {
        public InvalidStopSale(String message) {
            super(message);
        }
    }

    /** No stop-sale with the given id is attached to the excursion. */
    public static final class StopSaleNotFound extends CommercialsException {
        public StopSaleNotFound(UUID id) {
            super("stop-sale not found: " + id);
        }
    }

    /** An offer was invalid (bad percent/amount/days-before, or a missing/inverted window). */
    public static final class InvalidOffer extends CommercialsException {
        public InvalidOffer(String message) {
            super(message);
        }
    }

    /** No offer with the given id is attached to the excursion. */
    public static final class OfferNotFound extends CommercialsException {
        public OfferNotFound(UUID id) {
            super("offer not found: " + id);
        }
    }

    /**
     * A replace targeted a row that is already retired/withdrawn. Commercials rows are immutable — "editing"
     * means deactivate-old + create-new in one transaction — and only the ACTIVE row can be the old half:
     * replacing history would resurrect it as a live duplicate. Mapped to 409.
     */
    public static final class ReplaceTargetRetired extends CommercialsException {
        public ReplaceTargetRetired(String kind, UUID id) {
            super("cannot replace the " + kind + " " + id + " — it is already retired; create a new one instead");
        }
    }
}
