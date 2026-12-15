package com.example.demo.catalog.internal.domain.excursion.transfer;

import com.example.demo.shared.domain.money.Money;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/**
 * The configured transfer offering ("rule") for one area: which area, how long pickup takes, and what it costs.
 *
 * <p>An {@link Excursion} holds a set of these (one entry per area) when its {@link TransferPolicy} offers
 * transfer. Each rule carries its own {@code id} — a stable identity (distinct from {@code areaId}) that
 * survives edits so callers can address a specific rule. The id is generated internally by {@link #create};
 * callers never supply it (the canonical constructor takes it only so JPA can reconstitute from the database).
 *
 * <p>A zero {@code cost} means transfer is included, a positive one a surcharge — so "extra cost or not" is
 * simply {@code !cost.isZero()}, with no separate boolean.
 */
// Persisted only as a JSON element (TransferPolicy.areaTransfers) — a plain record, not @Embeddable: an
// embeddable with an `id` component would collide with the Excursion @Id column during DDL generation.
public record AreaTransfer(
        UUID id, // rule identity — auto-generated, stable across edits
        UUID areaId, // → geography Area; raw UUID keeps modules decoupled (no import / FK)
        PickupTimeWindow pickupWindow, // VO — pickup window in minutes (earliest .. latest)
        Money cost // VO — zero = transfer included; positive = surcharge (must match excursion costCurrency)
        ) implements Serializable {

    public AreaTransfer {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(areaId, "areaId must not be null");
        Objects.requireNonNull(pickupWindow, "pickupWindow must not be null");
        Objects.requireNonNull(cost, "cost must not be null");
    }

    /** Create a new transfer rule with a freshly generated id. */
    public static AreaTransfer create(UUID areaId, PickupTimeWindow pickupWindow, Money cost) {
        return new AreaTransfer(UUID.randomUUID(), areaId, pickupWindow, cost);
    }
}