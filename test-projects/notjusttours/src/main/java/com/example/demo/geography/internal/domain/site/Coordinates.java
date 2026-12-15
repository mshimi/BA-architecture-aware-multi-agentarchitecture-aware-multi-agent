package com.example.demo.geography.internal.domain.site;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A geographic point: latitude ∈ [-90, 90], longitude ∈ [-180, 180]. Validated on construction.
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coordinates {

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    public Coordinates(double lat, double lng) {
        // isFinite first: every comparison with NaN is false, so NaN passed the range check alone (D1).
        if (!Double.isFinite(lat) || !Double.isFinite(lng)
                || lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new IllegalArgumentException("Invalid coordinates: lat must be in [-90,90], lng in [-180,180]");
        }
        this.lat = lat;
        this.lng = lng;
    }

    public double lat() {
        return lat;
    }

    public double lng() {
        return lng;
    }
}
