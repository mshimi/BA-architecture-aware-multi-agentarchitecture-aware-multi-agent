package com.example.demo.getyourguide.internal.web.inbound.response;

/**
 * GetYourGuide's error vocabulary — the {@code errorCode} values their Supplier API defines, and which calls
 * each belongs to. Spelled exactly as on the wire.
 */
public enum GygErrorCode {
    /** Every call: credentials invalid. */
    AUTHORIZATION_FAILURE,
    /** Every call: no such product / not live — <strong>deactivates the option on their side</strong>. */
    INVALID_PRODUCT,
    /** Every call: the request is inconsistent, invalid or incomplete. */
    VALIDATION_FAILURE,
    /** Every call: anything unexpected on our side — triggers their booking retries. */
    INTERNAL_SYSTEM_FAILURE,
    /** reserve, book: not enough vacancies (never on get-availabilities). */
    NO_AVAILABILITY,
    /** reserve, book: a category the product does not sell ({@code ticketCategory} alongside). */
    INVALID_TICKET_CATEGORY,
    /** reserve, book: quantities outside the bounds ({@code participantsConfiguration} [+ {@code groupConfiguration}] alongside). */
    INVALID_PARTICIPANTS_CONFIGURATION,
    /** book: reservation unknown, expired or already used — they reserve again and retry. */
    INVALID_RESERVATION,
    /** cancel-booking: booking unknown or in a state that cannot be cancelled. */
    INVALID_BOOKING,
    /** cancel-booking, permitted refusal: already used by the traveller. */
    BOOKING_REDEEMED,
    /** cancel-booking, permitted refusal: the activity is over. */
    BOOKING_IN_PAST,
    /** cancel-booking, permitted refusal: already cancelled on our side. */
    BOOKING_ALREADY_CANCELLED,
    /** products list: the supplier id is not one of ours. */
    INVALID_SUPPLIER
}
