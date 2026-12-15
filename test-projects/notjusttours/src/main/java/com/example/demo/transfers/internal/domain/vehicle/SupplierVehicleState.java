package com.example.demo.transfers.internal.domain.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The lifecycle state of a {@link SupplierVehicle} — its {@link Status} — bundled into one embeddable value
 * object, so richer state data (e.g. a reason, a timestamp) can be added here later without touching the entity.
 * Built via {@link #of(Status)} / {@link #initial()}. No getters (the read side projects the column directly).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierVehicleState {

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    public static SupplierVehicleState of(Status status) {
        SupplierVehicleState state = new SupplierVehicleState();
        state.status = Objects.requireNonNull(status, "status");
        return state;
    }

    /** The initial state a supplier vehicle starts in. */
    public static SupplierVehicleState initial() {
        return of(Status.DRAFT);
    }

    /** Whether the vehicle is in the active (bookable) state. */
    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    /** The lifecycle status of a supplier vehicle. */
    public enum Status {
        DRAFT,
        ACTIVE,
        INACTIVE,
        RETIRED
    }
}
