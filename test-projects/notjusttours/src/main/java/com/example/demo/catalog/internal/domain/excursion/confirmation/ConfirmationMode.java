package com.example.demo.catalog.internal.domain.excursion.confirmation;

/**
 * How a booking of this excursion is confirmed — the ON-REQUEST feature's root switch
 * (see {@code docs/features/on-request-booking.md}).
 *
 * <p>A <em>fulfilment policy</em>, not a price or availability fact: it governs whether the customer
 * pays immediately at checkout or only after the supplier has confirmed the request. Modelled on
 * {@link com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement} — a small
 * enum with intent-named predicates, frozen onto the cart item at add-to-cart so the customer always
 * buys what they saw.
 *
 * <ul>
 *   <li>{@link #INSTANT} — bookable and payable immediately (the default; every excursion before this
 *       feature behaved this way).</li>
 *   <li>{@link #ON_REQUEST} — the supplier must confirm availability first; the customer submits a
 *       request at checkout and pays only after the confirmation.</li>
 * </ul>
 */
public enum ConfirmationMode {

    /** Pay at checkout, booking minted on payment — the classic flow. */
    INSTANT("Instant"),

    /** Supplier confirms first; the customer pays after the confirmation. */
    ON_REQUEST("On request");

    private final String displayName;

    ConfirmationMode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether checkout charges immediately — i.e. {@code INSTANT}. */
    public boolean paysImmediately() {
        return this == INSTANT;
    }

    /** Whether a supplier confirmation must precede payment — i.e. {@code ON_REQUEST}. */
    public boolean needsSupplierConfirmation() {
        return this == ON_REQUEST;
    }
}
