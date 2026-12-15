package com.example.demo.getyourguide.internal.domain.inventory;

import java.time.Instant;
import java.util.UUID;

/**
 * Entity owned by GygInventoryDay; bookingId is absent until confirmation.
 * Persistence state access is available; business construction and transitions remain deferred.
 */
public class InventoryClaim {

    private UUID id;

    private UUID reservationId;

    private UUID bookingId;

    private InventoryBucketReference bucket;

    private int units;

    private Instant expiresAt;

    private ClaimState state;

    protected InventoryClaim() {
    }
    static InventoryClaim hold(UUID id, UUID reservationId, InventoryBucketReference bucket, int units, Instant expiresAt) {
        return restore(new State(id,reservationId,null,bucket,units,expiresAt,ClaimState.HELD));
    }
    boolean active(Instant now) { return state==ClaimState.CONFIRMED || state==ClaimState.HELD && expiresAt.isAfter(now); }
    void confirm(UUID bookingId, Instant now) {
        if(state==ClaimState.CONFIRMED && java.util.Objects.equals(this.bookingId,bookingId)) return;
        if(state!=ClaimState.HELD || !expiresAt.isAfter(now)) throw new IllegalStateException("Reservation is no longer held");
        this.bookingId=java.util.Objects.requireNonNull(bookingId); state=ClaimState.CONFIRMED;
    }
    void release() { if(state==ClaimState.HELD || state==ClaimState.CONFIRMED) state=ClaimState.RELEASED; }
    void expire(Instant now) { if(state==ClaimState.HELD && !expiresAt.isAfter(now)) state=ClaimState.EXPIRED; }
    /** Detached persistence state; owned entities are included through their owner. */
    public State snapshot() {
        return new State(id, reservationId, bookingId, bucket, units, expiresAt, state);
    }

    /** Reconstitutes stored state without running business transitions. */
    public static InventoryClaim restore(State state) {
        InventoryClaim aggregate = new InventoryClaim();
        aggregate.id = state.id();
        aggregate.reservationId = state.reservationId();
        aggregate.bookingId = state.bookingId();
        aggregate.bucket = state.bucket();
        aggregate.units = state.units();
        aggregate.expiresAt = state.expiresAt();
        aggregate.state = state.state();
        return aggregate;
    }

    /** Data required to reconstruct the complete owned entity; not a business creation command. */
    public record State(
            UUID id,
            UUID reservationId,
            UUID bookingId,
            InventoryBucketReference bucket,
            int units,
            Instant expiresAt,
            ClaimState state) {
    }
}

