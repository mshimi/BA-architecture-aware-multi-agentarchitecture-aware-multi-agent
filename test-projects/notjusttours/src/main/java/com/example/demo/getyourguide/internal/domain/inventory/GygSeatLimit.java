package com.example.demo.getyourguide.internal.domain.inventory;

/** A channel ceiling, not an exclusive reservation against the source. */
public record GygSeatLimit(Mode mode, Integer seats) {
    public enum Mode { CAPPED, ALL_AVAILABLE }
    public GygSeatLimit {
        if (mode == null) throw new IllegalArgumentException("Choose a seat limit mode");
        if (mode == Mode.CAPPED && (seats == null || seats < 0))
            throw new IllegalArgumentException("Seat limit must be a nonnegative whole number");
        if (mode == Mode.ALL_AVAILABLE && seats != null)
            throw new IllegalArgumentException("All available seats must not specify a fixed limit");
    }
    public int effective(int capacity) { return mode == Mode.CAPPED ? Math.min(seats, capacity) : capacity; }
    public void validateCapacity(int capacity, int committed) {
        if (mode == Mode.CAPPED && seats > capacity) throw new IllegalArgumentException("GYG limit exceeds source capacity");
        if (effective(capacity) < committed) throw new IllegalArgumentException("Limit is below held and booked seats; pause sales instead");
    }
}
