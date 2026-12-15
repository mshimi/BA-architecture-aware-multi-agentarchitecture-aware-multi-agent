package com.example.demo.fulfilment.internal.domain.service;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/**
 * Where the collection time stands — for anything a driver has to arrive at.
 *
 * <p>One class for both kinds. It existed twice, in full, with <em>identical column names</em>
 * ({@code pickup_status}, {@code pickup_status_at}, {@code pickup_status_note}, {@code pickup_status_by}) in
 * both tables and only the enum differing: an excursion's pickup went {@code PENDING → SET}, a transfer ride's
 * went {@code SCHEDULED → ADJUSTED}. Two names for one idea, and a bug fixed on one copy would never have
 * reached the other.
 *
 * <p><strong>Three states, because the two kinds start in different places and that difference is real.</strong>
 * An excursion pickup is sold with no time at all — the supplier organises the run the evening before, so it
 * begins {@code PENDING} and the confirmation is owed to the customer. A ride is sold <em>with</em> its
 * collection time, so it begins {@code SET} and there is nothing outstanding. What both do afterwards is the
 * same: a flight moves, or ops re-times the drive, and the time becomes {@code ADJUSTED} — which is
 * {@code SET} plus the fact that somebody changed it, and is the state a "tell the customer again" queue reads.
 */
@Embeddable
public class PickupTime {

    /** Where it stands. */
    @Enumerated(EnumType.STRING)
    @Column(name = "pickup_status", length = 32)
    private Status status;

    /** The moment it reached that status. */
    @Column(name = "pickup_status_at")
    private Instant at;

    /** Why — the reason behind the move. */
    @Column(name = "pickup_status_note", length = 1000)
    private String note;

    /** Who moved it, where a person did. */
    @Column(name = "pickup_status_by")
    private UUID by;

    /** The states a collection time passes through. */
    public enum Status {

        /** No time yet — the confirmation is still owed to the customer. Where an excursion pickup starts. */
        PENDING,

        /** A time stands. Where a ride starts, and where a pickup arrives once the supplier has organised it. */
        SET,

        /** A time stands and it has been moved since — the flight shifted, or ops re-timed the drive. */
        ADJUSTED
    }

    // ── reads ────────────────────────────────────────────────────────────────────────────────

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

    /** Whether a time has been settled at all — {@code SET} or {@code ADJUSTED}, never {@code PENDING}. */
    public boolean isSet() {
        return status == Status.SET || status == Status.ADJUSTED;
    }

    // ── moves ────────────────────────────────────────────────────────────────────────────────

    /**
     * The first time somebody names one. Returns a new value; the owner adopts it.
     *
     * <p>Setting a time that already stands is a change, not a first answer, so it lands {@code ADJUSTED} —
     * which is what keeps "was this moved after we told the customer?" answerable from the state alone.
     */
    public PickupTime set(Instant at, String note, UUID by) {
        return of(isSet() ? Status.ADJUSTED : Status.SET, at, note, by);
    }

    /** Explicitly a move — for a caller that already knows a time stood. */
    public PickupTime adjusted(Instant at, String note, UUID by) {
        return of(Status.ADJUSTED, at, note, by);
    }

    /**
     * The adjustment has been seen and handled — {@code ADJUSTED} reads {@code SET} again, and the "tell the
     * customer again" queue clears. Empty unless a move actually stands to acknowledge: acknowledging a time
     * nobody changed records nothing, so a double-click cannot overwrite who saw the real one.
     */
    public java.util.Optional<PickupTime> acknowledged(Instant at, String note, UUID by) {
        if (status != Status.ADJUSTED) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(of(Status.SET, at, note, by));
    }

    public static PickupTime of(Status status, Instant at, String note, UUID by) {
        PickupTime state = new PickupTime();
        state.status = status;
        state.at = at;
        state.note = note;
        state.by = by;
        return state;
    }

    /** No time yet — how an excursion's pickup is minted. */
    public static PickupTime pending(Instant at) {
        return of(Status.PENDING, at, null, null);
    }

    /** A time already agreed — how a ride is minted. */
    public static PickupTime scheduled(Instant at) {
        return of(Status.SET, at, null, null);
    }
}
