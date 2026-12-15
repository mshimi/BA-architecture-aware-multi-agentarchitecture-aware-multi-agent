package com.example.demo.fulfilment.internal.domain.cancellation;

import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * The circumstances of a cancellation, handed in with the act — everything the aggregate cannot know by
 * itself: when it happened, who did it and in what capacity, why, and the words that go with it. One object
 * rather than five parameters, so every cancel in the chain carries the same grammar and a call site stays
 * readable.
 *
 * <p>{@code at} is never null — who did it may be nobody (weather calls a trip off), but when it happened is
 * never nothing. The rest may be null where the circumstance genuinely has no value: a system cancellation
 * has no operator note, a customer's own has no supplier note.
 *
 * @param at           the moment of the act — stamps the record and the state it moves
 * @param by           who did it, where a person did; {@code null} for the system
 * @param byRole       in what capacity — customer, admin, supplier, system
 * @param reason       the structured why, which the customer reads in their own language
 * @param note         the operator's own words, for colleagues; never shown to the customer
 * @param supplierNote why the supplier side looks like this — charged or not, the grounds for it
 * @param terms        decided money terms, where a person overrode the ladder; {@code null} on every
 *                     ordinary cancellation, which settles {@code byPolicy} exactly as before
 */
public record CancellationRequest(
        Instant at,
        UUID by,
        ActorRole byRole,
        CancellationReason reason,
        String note,
        String supplierNote,
        CancellationTerms terms) {

    public CancellationRequest {
        Objects.requireNonNull(at, "a cancellation always has a moment");
    }

    /** The ordinary request — no decided terms, the frozen ladder settles the money. */
    public CancellationRequest(Instant at, UUID by, ActorRole byRole, CancellationReason reason,
            String note, String supplierNote) {
        this(at, by, byRole, reason, note, supplierNote, null);
    }

    /** Whether the supplier bears the refund — {@code false} wherever nobody decided otherwise. */
    public boolean refundBorneBySupplier() {
        return terms != null && terms.refundBorneBySupplier();
    }
}
