package com.example.demo.supplier;

/**
 * A category of service a supplier can be assigned. Fixed business concepts, each tied to its own module —
 * adding one is a developer change, never an admin action. The services a supplier holds determine which
 * modules they can use.
 *
 * <p>Part of the {@code supplier} module's public API (module root).
 */
public enum ServiceType {

    EXCURSIONS,
    SAFARI_TRIPS,
    TRANSFERS
}
