package com.example.demo.catalog.internal.domain.excursion.transfer;

/**
 * Whether hotel transfer (pickup / drop-off) is part of booking an {@link Excursion}.
 *
 * <p>This is a <em>requirement rule</em>, not a kind of transfer: it governs whether a guest <em>must</em>,
 * <em>may</em>, or <em>cannot</em> have transfer when booking — it says nothing about the vehicle or service tier.
 *
 * <ul>
 *   <li>{@link #REQUIRED} — the excursion can only be booked <strong>with</strong> transfer included.</li>
 *   <li>{@link #OPTIONAL} — the guest chooses to book <strong>with or without</strong> transfer.</li>
 *   <li>{@link #UNAVAILABLE} — <strong>no</strong> transfer is offered for this excursion at all.</li>
 * </ul>
 *
 * <p>Ties into the publish gate: when transfer is {@link #REQUIRED} or {@link #OPTIONAL} the excursion must
 * have at least one active transfer area before it can go live (see {@code doc/catalog-module-design.md} §4.1).
 */
public enum TransferRequirement {

    /** Booking always includes transfer; the guest cannot opt out. */
    REQUIRED("Required"),

    /** Transfer can be added or skipped at the guest's choice. */
    OPTIONAL("Optional"),

    /** Transfer is not offered for this excursion. */
    UNAVAILABLE("Not available");

    private final String displayName;

    TransferRequirement(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Whether transfer can be part of a booking — i.e. {@code REQUIRED} or {@code OPTIONAL}. */
    public boolean transferOffered() {
        return this == REQUIRED || this == OPTIONAL;
    }

    /** Whether transfer is compulsory — the booking cannot proceed without it. */
    public boolean transferMandatory() {
        return this == REQUIRED;
    }

    /** Whether a booking may be made without transfer — i.e. {@code OPTIONAL} or {@code UNAVAILABLE}. */
    public boolean canBookWithoutTransfer() {
        return this == OPTIONAL || this == UNAVAILABLE;
    }

    /** Whether at least one active transfer area must exist before publishing (true when transfer is offered). */
    public boolean requiresTransferArea() {
        return transferOffered();
    }
}