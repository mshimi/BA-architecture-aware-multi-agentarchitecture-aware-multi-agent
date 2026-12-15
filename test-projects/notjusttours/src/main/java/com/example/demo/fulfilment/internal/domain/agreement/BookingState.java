package com.example.demo.fulfilment.internal.domain.agreement;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/**
 * Where the booking stands as a whole, and the circumstances of it getting there. Columns rather than JSON —
 * the status is what every list filters on.
 */
@Embeddable
public class BookingState {

    /** Where the booking stands. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private Status status;

    /** The moment it reached that status. */
    @Column(name = "status_at")
    private Instant at;

    /** Why — carried above all by a cancellation. */
    @Column(name = "status_note", length = 1000)
    private String note;

    /** Who moved it, where a person did. */
    @Column(name = "status_by")
    private UUID by;

    /**
     * The states a booking can be in.
     *
     * <p>None of them is derived from the trips beneath — the 6am weather cancellation leaves the booking
     * {@code OPEN} with nothing confirmed, which is the "phone these customers today" queue.
     *
     * <p><strong>There is no {@code CANCELLED} any more.</strong> It said the agreement was over: money
     * settled, seats released, the customer told, and terminal. {@code BLOCKED} says something else entirely
     * — an operator has frozen the booking and can unfreeze it. Nothing here can currently record that a
     * booking was called off, which is worth remembering when cancellation is rebuilt: it needs its own
     * state, not this one.
     */
    public enum Status {

        /** Alive — trips may still be added, replaced or cancelled. */
        OPEN,

        /** Everything ran its course — delivered, not shown for, or individually cancelled. */
        CLOSED,

        /**
         * Frozen — permanently. Nothing may move on it, and nothing ever will: there is no way out of this
         * state. Money is the reason it exists — once accounting pays against a booking's figures, no hand
         * may change them again.
         */
        BLOCKED
    }

    /** Whether the state currently reads {@code status}. */
    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public Status status() {
        return status;
    }

    public java.time.Instant at() {
        return at;
    }

    public String note() {
        return note;
    }

    public java.util.UUID by() {
        return by;
    }

    public boolean is(Status status) {
        return this.status == status;
    }

    /**
     * Whether the work may move from where it stands to {@code to}.
     *
     * <p><strong>{@code BLOCKED} is a one-way door.</strong> It exists for money: accounting freezes a
     * booking the moment supplier payment starts, and figures that money moved against may never change
     * again — so nothing leads out of it, not open, not close, nothing. It is reachable from both other
     * states (an operator may also freeze by hand), but entering it is final either way.
     *
     * <pre>
     *   OPEN ──close──▶ CLOSED
     *     ▲   ◀──open───┘
     *     │
     *     └────────┬─── block ──▶ BLOCKED   (terminal — no way out)
     *        (from OPEN or CLOSED)
     * </pre>
     *
     * <p>This lived as three if-guards inside {@code ExcursionBooking}, and as three different if-guards inside
     * {@code TransferBooking}. Neither could see the shape; both had to be edited to change it.
     */
    public boolean canMoveTo(Status to) {
        if (to == null || status == null || to == status) {
            return false;
        }
        return switch (to) {
            case OPEN -> status == Status.CLOSED;
            case CLOSED -> status == Status.OPEN;
            case BLOCKED -> status == Status.OPEN || status == Status.CLOSED;
        };
    }

    /** One legal step on — a new state, or empty when the table refuses it. */
    public java.util.Optional<BookingState> moveTo(Status to, Instant at, String note, UUID by) {
        if (!canMoveTo(to)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(of(to, at, note, by));
    }

    public static BookingState of(Status status, Instant at, String note, UUID by) {
        BookingState state = new BookingState();
        state.status = status;
        state.at = at;
        state.note = note;
        state.by = by;
        return state;
    }
}
