package com.example.demo.cart.internal.shared;

import com.example.demo.shared.domain.money.Money;
import java.util.Objects;
import java.util.UUID;

/**
 * A booking-local snapshot of the resolved transfer (hotel pickup) referenced by a {@link CommercialsRefs} — a
 * frozen copy owned by the booking module (never the catalog's own type) so the cart and order stay independent of
 * the catalog module and its later changes. Freezes the pickup area {@code id}, the pickup window (minutes before
 * the excursion start) and the resolved per-person / whole-party transfer surcharge. Persisted as JSON.
 */
public record AreaTransferSnapshot(UUID id, int pickupEarliestMinutes, int pickupLatestMinutes,
        Money perPerson, Money total) {

    public AreaTransferSnapshot {
        Objects.requireNonNull(id, "id must not be null");
    }
}
