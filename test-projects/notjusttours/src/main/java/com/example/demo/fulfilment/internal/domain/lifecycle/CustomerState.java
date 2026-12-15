package com.example.demo.fulfilment.internal.domain.lifecycle;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/**
 * Where a trip or ride stands with the customer — whether they have agreed to it, and whether they got it.
 *
 * <p>Deliberately shares no word with {@link SupplierState}: the customer <em>confirms</em>, the supplier
 * <em>accepts</em>, so a bare state name always says whose it is. Columns carry a {@code customer_} prefix so
 * both states sit side by side in the same row without overrides at every use.
 */
@Embeddable
public class CustomerState {

    /** Where it stands. */
    @Enumerated(EnumType.STRING)
    @Column(name = "customer_status", length = 32)
    private Status status;

    /** The moment it reached that status. */
    @Column(name = "customer_status_at")
    private Instant at;

    /** Why — the reason behind the move. */
    @Column(name = "customer_status_note", length = 1000)
    private String note;

    /** Who moved it, where a person did. */
    @Column(name = "customer_status_by")
    private UUID by;

    /** How a service stands with the person receiving it. */
    public enum Status {


        /** The customer holds it: they paid for it, or accepted what was offered. */
        CONFIRMED,

        /** It ran; the customer received it. */
        COMPLETED,

        /** It was there to be had and the customer did not come. */
        NO_SHOW,

        /** Called off: weather, a supplier who could not run it, a customer who pulled out. */
        CANCELLED,

        /** Replaced by a later trip or ride in the same booking; changed, not called off. */
        SUPERSEDED
    }

    /**
     * Whether this service still owes the customer something — it is offered or held, and its day is still to
     * come. The opposite of settled: run, not shown for, called off, or replaced.
     *
     * <p>This is the question a booking asks of every service beneath it to decide whether it may close, so it
     * lives here rather than being spelled out as a status list wherever it is needed.
     */
    public boolean isConfirmed() {
        return  status == Status.CONFIRMED;
    }

    /** Whether the state currently reads {@code status}. */
    public boolean is(Status status) {
        return this.status == status;
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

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
     * Whether the service may move from where it stands to {@code to}.
     *
     * <p>{@code CONFIRMED} is the only state anything leaves. The other four are outcomes — it ran, they did
     * not come, it was called off, it was replaced by another service that carries the obligation now — and an
     * outcome is not something a later act revises. A trip wrongly marked a no-show is corrected by recording
     * what actually happened, not by moving the state twice.
     *
     * <p>This table did not exist before: the states were assigned directly, from four different places, with
     * nothing checking that the move made sense.
     */
    public boolean canMoveTo(Status to) {
        return to != null && to != Status.CONFIRMED && status == Status.CONFIRMED;
    }

    /**
     * One legal step on — a new state, or empty when the table refuses it. Returns rather than throws, for the
     * same reason {@code SupplierState.moveTo} does: it does not know whose exception to raise.
     */
    public java.util.Optional<CustomerState> moveTo(Status to, Instant at, String note, UUID by) {
        return canMoveTo(to) ? java.util.Optional.of(of(to, at, note, by)) : java.util.Optional.empty();
    }

    public static CustomerState of(Status status, Instant at, String note, UUID by) {
        CustomerState state = new CustomerState();
        state.status = status;
        state.at = at;
        state.note = note;
        state.by = by;
        return state;
    }
}
