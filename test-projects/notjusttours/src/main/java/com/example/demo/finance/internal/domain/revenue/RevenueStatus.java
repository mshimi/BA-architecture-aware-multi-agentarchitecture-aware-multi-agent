package com.example.demo.finance.internal.domain.revenue;

/**
 * Where the booking's money physically is. Stripe collects at booking creation, so a revenue starts already
 * charged — the only question left is whether it has landed on the company account. The booking's own
 * lifecycle (open / closed / blocked) is deliberately not represented here: it never changes what was
 * charged, only the cost side cares about it.
 */
public enum RevenueStatus {

    /** Charged at Stripe; not yet on the company account. */
    COLLECTABLE,

    /** Landed on the company account — linked to the {@link Payout} the accountant recorded. */
    COLLECTED
}
