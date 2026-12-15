package com.example.demo.transfers.internal.domain.suppliertransfer;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The lifecycle state of a {@link SupplierTransferConfig} — its {@link Status} — bundled into one embeddable
 * value object, so richer state data can be added here later without touching the entity. Built via
 * {@link #of(Status)} / {@link #initial()}. No getters (the read side projects the column directly).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplierTransferConfigState {

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    public static SupplierTransferConfigState of(Status status) {
        SupplierTransferConfigState state = new SupplierTransferConfigState();
        state.status = Objects.requireNonNull(status, "status");
        return state;
    }

    /** The state a configuration starts in — active (a config is in effect by default). */
    public static SupplierTransferConfigState initial() {
        return of(Status.ACTIVE);
    }

    /** Whether the configuration is in the active (in-effect) state. */
    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    /** The lifecycle status of a configuration. */
    public enum Status {
        ACTIVE,
        INACTIVE
    }
}
