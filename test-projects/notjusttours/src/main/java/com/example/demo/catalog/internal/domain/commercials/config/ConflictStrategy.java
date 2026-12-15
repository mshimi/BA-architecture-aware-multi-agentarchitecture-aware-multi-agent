package com.example.demo.catalog.internal.domain.commercials.config;

/**
 * Decides which price rule wins when several apply to the same date/slot. All four are implemented
 * as total orders (resolution in {@code Pricing.wins}):
 *
 * <ul>
 * <li>{@link #CHEAPEST_FIRST} — lowest cost; ties → higher priority, then newer.</li>
 * <li>{@link #NEWEST} — most recently created; ties → cheaper.</li>
 * <li>{@link #PRIORITY} — highest {@code priority}; ties → cheaper, then newer.</li>
 * <li>{@link #MOST_SPECIFIC} — most narrowing constraints (explicit start times +4, bounded booking
 * window +2, closed departure window +1); ties → higher priority, cheaper, newer.</li>
 * </ul>
 */
public enum ConflictStrategy {
    CHEAPEST_FIRST,
    NEWEST,
    PRIORITY,
    MOST_SPECIFIC
}
