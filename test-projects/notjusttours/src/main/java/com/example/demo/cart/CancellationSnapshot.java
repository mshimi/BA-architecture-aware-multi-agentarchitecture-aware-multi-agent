package com.example.demo.cart;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A booking-local snapshot of the cancellation policy referenced by a {@link CommercialsRefs} — a frozen copy owned
 * by the booking module (never the catalog's own type) so the cart and order stay independent of the catalog module
 * and its later changes. Freezes the policy id, name and its refund tiers, so the refund owed on a cancellation can
 * be computed from the item alone. Persisted as JSON.
 */
public record CancellationSnapshot(UUID id, String name, List<Tier> tiers) {

    public CancellationSnapshot {
        Objects.requireNonNull(id, "id must not be null");
        tiers = tiers == null ? List.of() : List.copyOf(tiers);
    }

    /**
     * The refund percentage that applies when {@code hoursBeforeDeparture} remain: the most generous tier whose
     * threshold is still met (the highest {@code hoursBeforeDeparture} that is {@code <=} the hours remaining). When
     * no tier's threshold is met (cancelled too late, or no policy), nothing is refunded — {@code 0}.
     */
    public int refundPercentFor(long hoursBeforeDeparture) {
        return tiers.stream()
                .filter(tier -> hoursBeforeDeparture >= tier.hoursBeforeDeparture())
                .max(Comparator.comparingInt(Tier::hoursBeforeDeparture))
                .map(Tier::refundPercent)
                .orElse(0);
    }

    /** One refund tier: how many hours before departure it applies, and what percent is refunded. */
    public record Tier(int hoursBeforeDeparture, int refundPercent) {
    }
}
