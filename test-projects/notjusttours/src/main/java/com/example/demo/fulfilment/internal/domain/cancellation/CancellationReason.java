package com.example.demo.fulfilment.internal.domain.cancellation;

/**
 * Why a service was called off — the structured half of a cancellation's explanation.
 *
 * <p><strong>It says WHY. It never says HOW MUCH.</strong> No figure on a cancellation is derived from this
 * value, and none may be: deriving the refund from the reason would move money whenever someone re-labelled a
 * cancellation, and it assumes every "bad weather" settles the same way when in truth one supplier eats the
 * loss and the next charges for the day regardless. The money is decided beside it, deliberately, every time
 * (see {@code docs/admin-cancel-excursion-booking.md} §2).
 *
 * <p>Structured rather than free text for two reasons that free text cannot serve: the customer reads it in
 * their own language (the storefront translates the NAME — this module never sends a sentence), and cancelled
 * departures are counted by cause. The operator's own words live on in the note beside it.
 */
public enum CancellationReason {

    /** Sea state, wind, storm — the departure could not run safely. */
    WEATHER,

    /** The local operator called the departure off. */
    SUPPLIER_CANCELLED,

    /** The boat, bus or equipment was unavailable. */
    VEHICLE_OR_EQUIPMENT,

    /** The departure did not reach the numbers it needed. */
    TOO_FEW_TRAVELLERS,

    /** A port closure, an authority's instruction, a medical or safety call. */
    SAFETY_OR_AUTHORITY,

    /** The departure no longer runs at all. */
    SCHEDULE_CHANGED,

    /** Our own mistake — the booking could not be seated. */
    OVERBOOKED,

    /** The customer asked us to cancel it for them. */
    CUSTOMER_REQUEST,

    /** The payment failed, was reversed, or never completed. */
    PAYMENT_PROBLEM,

    /** Anything else; the note carries the detail. */
    OTHER
}
