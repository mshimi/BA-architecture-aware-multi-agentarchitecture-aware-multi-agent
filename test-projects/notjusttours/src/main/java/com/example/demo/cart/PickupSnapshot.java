package com.example.demo.cart;

import com.example.demo.geography.LocationType;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Objects;
import java.util.UUID;

/**
 * A booking-local snapshot of the pickup place (the geography {@code Location} — a hotel, airport, …) the customer
 * chose for a transfer / excursion. A frozen copy owned by the booking module (never geography's own type) so the
 * cart and order stay independent of the geography module and its later changes. Freezes the place {@code id},
 * {@code slug}, display {@code name}, the {@code areaId} it resolved to (the area that priced the transfer), and its
 * {@link LocationType type} (so a transfer leg knows whether its start/target is an AIRPORT or HOTEL). Persisted as
 * JSON; {@code type} is nullable for snapshots frozen before it was captured.
 */
public record PickupSnapshot(UUID id, String slug, Translated<String> name, UUID areaId, LocationType type) {

    public PickupSnapshot {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(areaId, "areaId must not be null");
    }
}
