package com.example.demo.transfers.internal.domain.suppliertransfer;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The lifecycle state of a {@link Trip} — its {@link Status} — bundled into one embeddable value object, so
 * richer state data (e.g. a reason, a timestamp) can be added here later without touching the entity. Built via
 * {@link #of(Status)} / {@link #initial()}. No getters (the read side projects the column directly).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripState {

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    public static TripState of(Status status) {
        TripState state = new TripState();
        state.status = Objects.requireNonNull(status, "status");
        return state;
    }

    /** The initial state a trip starts in. */
    public static TripState initial() {
        return of(Status.INACTIVE);
    }

    /** Whether the trip is in the active (bookable) state. */
    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    /** Whether the trip has been removed (its terminal state). */
    public boolean isRemoved() {
        return status == Status.REMOVED;
    }

    /** Transition to {@code ACTIVE} (an inactive trip becomes bookable). Rejected once removed. */
    public TripState activated() {
        return transitionTo(Status.ACTIVE);
    }

    /** Transition to {@code INACTIVE} (an active trip is taken offline). Rejected once removed. */
    public TripState deactivated() {
        return transitionTo(Status.INACTIVE);
    }

    /** Transition to {@code REMOVED} — a terminal state; idempotent if already removed. */
    public TripState removed() {
        return status == Status.REMOVED ? this : of(Status.REMOVED);
    }

    /** {@code REMOVED} is terminal — no transition out of it is allowed; every other state may change freely. */
    private TripState transitionTo(Status target) {
        if (status == Status.REMOVED) {
            throw new IllegalStateException("a removed trip cannot change state");
        }
        return of(target);
    }

    /** The lifecycle status of a trip. */
    public enum Status {
        ACTIVE,
        INACTIVE,
        REMOVED
    }
}
