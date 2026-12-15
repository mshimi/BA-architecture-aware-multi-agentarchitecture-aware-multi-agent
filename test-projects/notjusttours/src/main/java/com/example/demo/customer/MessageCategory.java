package com.example.demo.customer;

/**
 * A kind of message the agency sends a customer — the unit a customer opts in and out of, and the unit anything
 * about to send them something asks permission for.
 *
 * <p>The split that matters is {@link #consentRequired()}: <strong>service</strong> messages are about a trip
 * the customer has already bought, so they ride the booking contract and need no marketing consent;
 * <strong>marketing</strong> messages sell them something new and may only be sent against a recorded consent
 * (see {@code MarketingConsent}). Getting a customer to a boat they paid for is not advertising; telling them
 * about next week's discount is.
 *
 * <p>Every category here is one this system can actually send today — do not add speculative ones. A category
 * that nothing raises is a switch the customer flips with no effect, which is worse than no switch.
 */
public enum MessageCategory {

    /** Confirmation, reschedule, cancellation — the booking itself changed. Cannot be switched off. */
    BOOKING_UPDATES(false),

    /** "Your trip is tomorrow, pickup 07:30 from the lobby." Service, but a customer may decline it. */
    TRIP_REMINDERS(false),

    /** The post-trip follow-up asking how it went. Service (they bought the trip), still declinable. */
    REVIEW_REQUESTS(false),

    /** Offers and discounts — advertising. Marketing consent required. */
    PROMOTIONS(true),

    /** The regular round-up of what is new in the destination. Marketing consent required. */
    NEWSLETTER(true),

    /** "You left an excursion in your cart" before it expires. Selling, so marketing consent required. */
    ABANDONED_CART(true);

    private final boolean consentRequired;

    MessageCategory(boolean consentRequired) {
        this.consentRequired = consentRequired;
    }

    /**
     * Whether this category may only be sent against a recorded marketing consent. False for messages about a
     * trip the customer already bought.
     */
    public boolean consentRequired() {
        return consentRequired;
    }

    /** Whether this category is about a booking the customer already has, rather than selling them a new one. */
    public boolean service() {
        return !consentRequired;
    }
}
