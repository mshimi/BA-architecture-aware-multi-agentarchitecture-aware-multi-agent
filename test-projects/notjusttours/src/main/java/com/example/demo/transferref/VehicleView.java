package com.example.demo.transferref;

import java.util.UUID;

/**
 * Read model for the {@code Vehicle} aggregate, as a sealed interface over its two audiences: the full
 * {@link Admin} projection (includes the {@code active} lifecycle flag) and the trimmed {@link Supplier}
 * projection (no lifecycle flag — suppliers only ever see active, assignable vehicles). Both expose the common
 * accessors.
 */
public sealed interface VehicleView permits VehicleView.Admin, VehicleView.Supplier {

    UUID id();

    String make();

    String model();

    VehicleCategory category();

    UUID imageId();

    /** Full admin projection — includes the {@code active} state. */
    record Admin(UUID id, String make, String model, VehicleCategory category, UUID imageId, boolean active)
            implements VehicleView {
    }

    /** Trimmed supplier projection — active vehicles only; no lifecycle flag. */
    record Supplier(UUID id, String make, String model, VehicleCategory category, UUID imageId)
            implements VehicleView {
    }
}
