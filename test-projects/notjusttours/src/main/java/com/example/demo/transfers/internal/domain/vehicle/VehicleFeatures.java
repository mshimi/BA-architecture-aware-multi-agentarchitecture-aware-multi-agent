package com.example.demo.transfers.internal.domain.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The features / amenities a {@link SupplierVehicle} offers — a set of boolean flags (air-conditioning, wifi, a
 * child seat, wheelchair access) bundled into one embeddable value object. Built via
 * {@link #of(boolean, boolean, boolean, boolean)}. No getters (the read side projects the columns directly).
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VehicleFeatures {

    @Column(name = "air_conditioning", nullable = false)
    private boolean airConditioning;

    @Column(name = "wifi", nullable = false)
    private boolean wifi;

    @Column(name = "child_seat", nullable = false)
    private boolean childSeat;

    @Column(name = "wheelchair_accessible", nullable = false)
    private boolean wheelchairAccessible;

    public static VehicleFeatures of(boolean airConditioning, boolean wifi, boolean childSeat,
                                     boolean wheelchairAccessible) {
        VehicleFeatures features = new VehicleFeatures();
        features.airConditioning = airConditioning;
        features.wifi = wifi;
        features.childSeat = childSeat;
        features.wheelchairAccessible = wheelchairAccessible;
        return features;
    }
}
