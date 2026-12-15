package com.example.demo.catalog.internal.domain.excursion.cancellation;

import java.util.ArrayList;
import java.util.List;

/**
 * Fluent builder for {@link CancellationPolicy}: set the name / notes and add cancellation tiers, then
 * {@link #build()}. When no tiers are supplied (null / empty), it falls back to the {@link #DEFAULT_TIERS
 * default schedule} instead of failing — a convenience for assembling a policy up front. The
 * {@link CancellationPolicy} invariants (ordering, monotonic refunds) are still enforced by
 * {@link CancellationPolicy#create}.
 */
public class CancellationPolicyBuilder {

    /** The fallback schedule when none is given: 100% refund ≥48h before departure, 50% ≥24h, else 0%. */
    public static final List<CancellationTier> DEFAULT_TIERS = List.of(
            new CancellationTier(48, 100, 0),
            new CancellationTier(24, 50, 1));

    private String name = "Standard";
    private String notes = "";
    private List<CancellationTier> tiers;

    /** Set the policy name (defaults to {@code "Standard"}). */
    public CancellationPolicyBuilder name(String name) {
        this.name = name;
        return this;
    }

    /** Set the optional notes. */
    public CancellationPolicyBuilder notes(String notes) {
        this.notes = notes;
        return this;
    }

    /** Replace the tiers wholesale ({@code sortOrder} is reassigned by {@link CancellationPolicy#create}). */
    public CancellationPolicyBuilder tiers(List<CancellationTier> tiers) {
        this.tiers = tiers;
        return this;
    }

    /** Add a single tier: {@code refundPercent}% refund when cancelled at least {@code hoursBeforeDeparture} hours out. */
    public CancellationPolicyBuilder tier(int hoursBeforeDeparture, int refundPercent) {
        if (tiers == null) {
            tiers = new ArrayList<>();
        }
        tiers.add(new CancellationTier(hoursBeforeDeparture, refundPercent, tiers.size()));
        return this;
    }

    /** Assemble the {@link CancellationPolicy}, using {@link #DEFAULT_TIERS} when no tiers were supplied. */
    public CancellationPolicy build() {
        List<CancellationTier> effectiveTiers = (tiers == null || tiers.isEmpty()) ? DEFAULT_TIERS : tiers;
        return CancellationPolicy.create(name, notes, effectiveTiers);
    }
}