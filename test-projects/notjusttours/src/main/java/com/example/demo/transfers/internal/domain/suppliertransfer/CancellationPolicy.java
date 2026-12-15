package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.transfers.TransfersException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The refund schedule a transfer applies when a booking is cancelled — a value object owning its own id plus an
 * ordered set of {@link CancellationTier}s, sorted from the most-generous threshold (furthest in advance) down to
 * the least. Editing produces a fresh id (replace, not in-place mutation). Persisted as a single JSON document on
 * the {@link SupplierTransferConfig}. Mirrors the excursion module's cancellation policy.
 *
 * <p>Invariants (enforced in the canonical constructor, so they hold for both {@link #create} and a JSON reload):
 * a non-blank name; at least one tier; tiers strictly ordered by hours descending (no duplicate thresholds); and
 * monotonic refunds — as hours decrease the refund percent never increases (closer to the trip must never grant
 * more).
 */
public record CancellationPolicy(UUID id, String name, String notes, List<CancellationTier> tiers)
        implements Serializable {

    public CancellationPolicy {
        Objects.requireNonNull(id, "id must not be null");
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) {
            throw new TransfersException.InvalidCancellationPolicy("name must not be blank");
        }
        if (tiers == null || tiers.isEmpty()) {
            throw new TransfersException.InvalidCancellationPolicy("at least one tier is required");
        }
        tiers = List.copyOf(tiers);
        int prevHours = Integer.MAX_VALUE;
        int prevRefund = 101; // above the max so the first tier always passes
        for (CancellationTier tier : tiers) {
            if (tier.hoursBeforeDeparture() >= prevHours) {
                throw new TransfersException.InvalidCancellationPolicy(
                        "tiers must be ordered by hoursBeforeDeparture descending with no duplicates");
            }
            if (tier.refundPercent() > prevRefund) {
                throw new TransfersException.InvalidCancellationPolicy(
                        "refund percent must not increase as the trip nears");
            }
            prevHours = tier.hoursBeforeDeparture();
            prevRefund = tier.refundPercent();
        }
        notes = notes == null ? "" : notes.strip();
    }

    /**
     * Build a fresh policy (new id) from a name, optional notes and the tiers. The tiers are ordered canonically
     * (hours descending) and their {@code sortOrder} reassigned by position; the invariants above are then
     * enforced by the canonical constructor.
     */
    public static CancellationPolicy create(String name, String notes, List<CancellationTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new TransfersException.InvalidCancellationPolicy("at least one tier is required");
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

    /** The default schedule: 100% refund ≥48h before the trip, 50% ≥24h, else 0%. */
    public static CancellationPolicy defaults() {
        return create("Standard", "", List.of(
                new CancellationTier(48, 100, 0),
                new CancellationTier(24, 50, 1)));
    }

    /**
     * The refund percent for a cancellation made {@code hoursRemaining} hours before the trip: the first tier
     * (highest hours) whose threshold is met, or 0 when none applies.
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
