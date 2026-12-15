package com.example.demo.fulfilment.internal.domain.lifecycle;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/**
 * How far word of a trip or ride has reached the company that will run it, and what they said back.
 *
 * <p><strong>Not a gate.</strong> A customer who has paid holds their service from the moment it is made; this
 * tracks the conversation happening alongside, never permission to sell. Columns carry a {@code supplier_}
 * prefix so both states sit side by side in the same row.
 */
@Embeddable
public class SupplierState {

    /** How far the conversation has got. */
    @Enumerated(EnumType.STRING)
    @Column(name = "supplier_status", length = 32)
    private Status status;

    /** The moment it reached that status. */
    @Column(name = "supplier_status_at")
    private Instant at;

    /** Why — above all the grounds for declining. */
    @Column(name = "supplier_status_note", length = 1000)
    private String note;

    /** Who moved it, where a person did. */
    @Column(name = "supplier_status_by")
    private UUID by;

    /** The stages of telling a supplier and hearing back. */
    public enum Status {

        /** It exists but the supplier does not know about it yet. */
        DRAFT,

        /** The message is on its way to them. */
        SENT,

        /** They confirmed receiving it, without yet saying whether they will run it. */
        INFORMED,

        /** They have said they will run it. */
        ACCEPTED,

        /** They cannot take it; operations must find another supplier or call it off. */
        DECLINED
    }

    /**
     * Whether the supplier has been engaged — the message went out ({@code SENT}), they received it
     * ({@code INFORMED}) or they will run it ({@code ACCEPTED}). An engaged supplier holds our details, so
     * they must hear when those details change or the service dies. A {@code DRAFT} supplier never knew; a
     * {@code DECLINED} one already walked away.
     */
    public boolean engaged() {
        return status == Status.SENT || status == Status.INFORMED || status == Status.ACCEPTED;
    }

    /** Whether the supplier must be told the service died — exactly the engaged ones. */
    public boolean needsCancellationNotice() {
        return engaged();
    }

    /**
     * Whether the supplier demonstrably <em>has</em> the booking — they confirmed receiving it
     * ({@code INFORMED}) or will run it ({@code ACCEPTED}). Stricter than {@link #engaged()}: {@code SENT}
     * only says a message left us. What facts sourced from the supplier (the pickup time they organize)
     * require.
     */
    public boolean acknowledged() {
        return status == Status.INFORMED || status == Status.ACCEPTED;
    }

    /** Where the conversation stands — the read surface and the transition rule's input. */
    public Status status() {
        return status;
    }

    public Instant at() {
        return at;
    }

    public String note() {
        return note;
    }

    public UUID by() {
        return by;
    }

    /**
     * Whether the conversation may move to {@code to} from here.
     *
     * <p>Forward, the steps never skip the facts: a message can only go out once ({@code DRAFT → SENT}),
     * receipt can only be confirmed for something sent, acceptance implies having it ({@code SENT} or
     * {@code INFORMED}), and a decline is open to anyone engaged — including a supplier backing out after
     * accepting.
     *
     * <p><strong>Back to {@code DRAFT} is always open, from anywhere.</strong> It is the one move that is not
     * a step along the ladder but a reset of it: the request went to the wrong company, or the trip changed so
     * much that what they agreed to no longer describes it. Saying "start this conversation again" has to be
     * possible from every state — most of all from {@code DECLINED}, which is otherwise terminal and which is
     * exactly where somebody stands when they need to approach a different supplier.
     *
     * <p>The reset is not free of consequence and this table does not pretend otherwise: a supplier who was
     * {@code INFORMED} or {@code ACCEPTED} still believes they are running it, and returning the record to
     * {@code DRAFT} does not un-tell them. Telling them is the caller's job — which is why the reset carries
     * a note like every other move.
     */
    public boolean canMoveTo(Status to) {
        if (to == null || status == null) {
            return false;
        }
        return switch (to) {
            case DRAFT -> true; // always — a reset of the conversation, not a step along it
            case SENT -> status == Status.DRAFT;
            case INFORMED -> status == Status.SENT;
            case ACCEPTED -> status == Status.SENT || status == Status.INFORMED;
            case DECLINED -> status == Status.SENT || status == Status.INFORMED
                    || status == Status.ACCEPTED;
        };
    }

    /**
     * The conversation one legal step on — a new state, or empty when the step is not one this table allows.
     *
     * <p>Returns rather than throws on purpose: this class does not know whether its owner is a trip or a ride,
     * and so cannot know whether the refusal should surface as a {@code TripException} or a
     * {@code RideException}. The caller knows, and raises its own.
     */
    public java.util.Optional<SupplierState> moveTo(Status to, Instant at, String note, UUID by) {
        return canMoveTo(to) ? java.util.Optional.of(of(to, at, note, by)) : java.util.Optional.empty();
    }

    public static SupplierState of(Status status, Instant at, String note, UUID by) {
        SupplierState state = new SupplierState();
        state.status = status;
        state.at = at;
        state.note = note;
        state.by = by;
        return state;
    }
}
