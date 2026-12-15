package com.example.demo.catalog.internal.domain.excursion.cancellation;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The refund schedule an excursion applies when a booking is cancelled — a value object owning its own id
 * plus an ordered set of {@link CancellationTier}s, sorted from the most-generous threshold (furthest in
 * advance) down to the least. Each excursion owns its policy; editing produces a fresh id (replace, not
 * in-place mutation) so history stays auditable. Persisted as a single JSON document on the excursion.
 *
 * <p>Invariants (enforced in the canonical constructor, so they hold for both {@link #create} and a JSON
 * reload): a non-blank name; at least one tier; tiers strictly ordered by hours descending (no duplicate
 * thresholds); and monotonic refunds — as hours decrease the refund percent never increases (closer to
 * pickup must never grant more).
 */
public record CancellationPolicy(UUID id, String name, String notes, List<CancellationTier> tiers)
        implements Serializable {

    public CancellationPolicy {
        Objects.requireNonNull(id, "id must not be null");
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) {
            throw new ExcursionException.InvalidCancellationPolicy("name must not be blank");
        }
        if (tiers == null || tiers.isEmpty()) {
            throw new ExcursionException.InvalidCancellationPolicy("at least one tier is required");
        }
        tiers = List.copyOf(tiers);
        int prevHours = Integer.MAX_VALUE;
        int prevRefund = 101; // above the max so the first tier always passes
        for (CancellationTier tier : tiers) {
            if (tier.hoursBeforeDeparture() >= prevHours) {
                throw new ExcursionException.InvalidCancellationPolicy(
                        "tiers must be ordered by hoursBeforeDeparture descending with no duplicates");
            }
            if (tier.refundPercent() > prevRefund) {
                throw new ExcursionException.InvalidCancellationPolicy(
                        "refund percent must not increase as departure nears");
            }
            prevHours = tier.hoursBeforeDeparture();
            prevRefund = tier.refundPercent();
        }
        notes = notes == null ? "" : notes.strip();
    }

    /**
     * Build a fresh policy (new id) from a name, optional notes and the tiers. The tiers are ordered
     * canonically (hours descending) and their {@code sortOrder} reassigned by position (any {@code sortOrder}
     * the caller supplied is ignored); the invariants above are then enforced by the canonical constructor.
     */
    public static CancellationPolicy create(String name, String notes, List<CancellationTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new ExcursionException.InvalidCancellationPolicy("at least one tier is required");
        }
        List<CancellationTier> ordered = new ArrayList<>(tiers);
        ordered.sort(Comparator.comparingInt(CancellationTier::hoursBeforeDeparture).reversed());
        List<CancellationTier> built = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            CancellationTier tier = ordered.get(i);
            built.add(new CancellationTier(tier.hoursBeforeDeparture(), tier.refundPercent(), i));
        }
        return new CancellationPolicy(UUID.randomUUID(), name, notes, built);
    }

    /**
     * The refund percent for a cancellation made {@code hoursRemaining} hours before departure: the first
     * tier (highest hours) whose threshold is met, or 0 when none applies.
     */
    public int refundPercentFor(int hoursRemaining) {
        for (CancellationTier tier : tiers) { // canonical order: hours descending
            if (tier.hoursBeforeDeparture() <= hoursRemaining) {
                return tier.refundPercent();
            }
        }
        return 0;
    }
}
