package com.example.demo.fulfilment.internal.domain.cancellation;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The terms a trip or ride may be cancelled under, frozen onto it when it was sold — the terms they booked
 * under are the terms they keep, whatever the supplier changes later.
 *
 * <p><strong>Deadlines, not durations.</strong> Each tier carries the <em>moment</em> it expires, resolved
 * against the service's own schedule at the point of sale, rather than a number of hours to be measured
 * against whatever the schedule says later. A relative term is not the same promise: it silently re-anchors
 * every time the service moves, so a customer who pushes their trip a month out walks back inside the
 * hundred-percent window and cancels for free — and with the pickup now movable from the customer's own door,
 * that is a door, not a hypothetical. The hours the term was quoted in are kept beside the deadline as the
 * record of what was said; the deadline is what is enforced.
 *
 * <p>A reschedule that genuinely should move the deadlines — a supplier postponing the trip — must therefore
 * re-anchor them deliberately, as part of that change. That it takes a deliberate act is the point.
 *
 * <p>A record because it is stored as JSONB. Each tier carries its own id, so a cancellation can name the tier
 * it applied.
 */
public record CancellationPolicy(

        /** The policy this was copied from, kept for tracing. */
        UUID policyId,

        /** Its name as it read at sale, so a human can recognise it. */
        String name,

        /** The refund tiers. An empty list means nothing is refundable. */
        List<Tier> tiers) {

    public CancellationPolicy {
        tiers = tiers == null ? List.of() : List.copyOf(tiers);
    }

    public static CancellationPolicy of(UUID policyId, String name, List<Tier> tiers) {
        return new CancellationPolicy(policyId, name, tiers);
    }

    /**
     * The tier that applies to a cancellation at {@code now} — the most generous one whose deadline has not
     * passed. Empty when every deadline is behind us, or when there are no tiers at all: nothing is refunded.
     *
     * <p>Chosen by refund, not by deadline: the tiers are what a supplier wrote down, and nothing guarantees
     * the later deadline is the meaner one. Picking the best still-open term is what the customer was
     * promised either way, and it cannot be broken by a policy listed out of order.
     */
    public Optional<Tier> tierFor(LocalDateTime now) {
        return tiers.stream()
                .filter(tier -> tier.isOpenAt(now))
                .max(Comparator.comparingInt(Tier::refundPercent));
    }

    /**
     * What share comes back on a cancellation at {@code now} — {@code 0} when no tier is still open, which is
     * also the answer for a policy with no tiers at all.
     *
     * <p>Here rather than at the call site because it is the policy's own arithmetic: reading a tier out,
     * asking it for its percent and defaulting to nothing is one question — "what do they get back?" — and
     * every service that can be cancelled asks it the same way.
     */
    public int refundPercentAt(LocalDateTime now) {
        return tierFor(now).map(Tier::refundPercent).orElse(0);
    }

    /**
     * One refund tier: the moment it expires, what share comes back until then, and — for the record — the
     * lead time it was quoted as when the service was sold.
     */
    public record Tier(

            UUID id,

            /** The term as the supplier wrote it, kept so a human can still read "48 hours before". */
            int hoursBeforeDeparture,

            /**
             * When this tier stops applying — resolved from the service's schedule at the point of sale, and
             * fixed from then on. Null only where the service had no knowable moment to resolve against, in
             * which case the tier can never be relied on and so never applies.
             */
            LocalDateTime until,

            /** What share comes back while the tier is open. */
            int refundPercent) {

        public static Tier of(UUID id, int hoursBeforeDeparture, LocalDateTime until, int refundPercent) {
            return new Tier(id, hoursBeforeDeparture, until, refundPercent);
        }

        /** Whether a cancellation at {@code now} still falls inside this tier — the deadline itself counts. */
        public boolean isOpenAt(LocalDateTime now) {
            return until != null && now != null && !now.isAfter(until);
        }
    }
}
