package com.example.demo.fulfilment.internal.domain.agreement;

/**
 * Which kind of thing was bought — the Java side of the {@code kind} discriminator column.
 *
 * <p><strong>Every constant's name must equal its {@code @DiscriminatorValue} exactly.</strong> That is the
 * whole point of this type: the discriminator is what the database sorts rows by, and until now the same two
 * words lived as bare strings in six unrelated places — both {@code @DiscriminatorValue}s, both
 * {@code announceCreated} calls, and the Jackson {@code @JsonSubTypes} on {@code BookingView} and
 * {@code BookingSummaryView}. Nothing tied them together, so a typo in any one of them would have surfaced as
 * a row that loads as the wrong class or a view that will not deserialise.
 *
 * <p>Kept as an enum rather than a string so a {@code switch} over it is exhaustive: when {@code SAFARI}
 * arrives, every place that has to decide per kind fails to compile instead of quietly falling through a
 * default.
 */
public enum BookingKind {

    /** One excursion, one trip — the trip's life is the booking's own. */
    EXCURSION,

    /** One or more drives, each settling with its own company. */
    TRANSFER
}
