package com.example.demo.fulfilment.internal.domain.agreement;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/**
 * Where one money movement stands, and the circumstances of it getting there.
 */
@Embeddable
public class PaymentState {

    /** Where the movement stands. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private Status status;

    /** The moment it reached that status. */
    @Column(name = "status_at")
    private Instant at;

    /** Why — the reason behind the move. */
    @Column(name = "status_note", length = 1000)
    private String note;

    /** Who moved it, where a person did. */
    @Column(name = "status_by")
    private UUID by;

    /** Where the movement stands — the read surface. */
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

    /** The states a movement passes through. */
    public enum Status {

        /** Owed or promised, not yet settled — a replacement's top-up the customer has not paid yet. */
        PENDING,

        /** The money actually moved. */
        SETTLED
    }

    public static PaymentState of(Status status, Instant at, String note, UUID by) {
        PaymentState state = new PaymentState();
        state.status = status;
        state.at = at;
        state.note = note;
        state.by = by;
        return state;
    }
}
