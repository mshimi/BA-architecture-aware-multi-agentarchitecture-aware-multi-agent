package com.example.demo.catalog.internal.domain.commercials.schedule;

/**
 * How a schedule allocates seats — a sealed set with two members. {@link PerDeparture} gives every departure
 * its own count; {@link Pooled} shares the count across all of a day's departures. The booking context uses
 * {@link #kind()} to decide whether to draw remaining seats from a per-departure count or a shared daily pool.
 *
 * <p>An in-memory value derived from the persisted schedule columns (kind + seats); {@link Schedule#capacity()}
 * rebuilds it on demand.
 */
public sealed interface Capacity permits Capacity.PerDeparture, Capacity.Pooled {

    CapacityKind kind();

    /** The base number of seats — per departure, or per day for a pool. */
    int seats();

    record PerDeparture(int seats) implements Capacity {
        @Override
        public CapacityKind kind() {
            return CapacityKind.PER_DEPARTURE;
        }
    }

    record Pooled(int seats) implements Capacity {
        @Override
        public CapacityKind kind() {
            return CapacityKind.POOLED;
        }
    }
}
