package com.example.demo.catalog.internal.domain.commercials.schedule;

/**
 * The persisted discriminator for a {@link Capacity} strategy: {@link #PER_DEPARTURE} (every departure gets its
 * own seat count) or {@link #POOLED} (the seats are shared across a day's departures).
 */
public enum CapacityKind {

    /**
     * Each departure has its own independent seat count. {@code seats} is the allotment for <em>one</em>
     * {@code (date, slot)} departure, and every slot is sold down separately — e.g. {@code seats = 10} means
     * 10 seats for the 09:00 trip AND another 10 for the 14:00 trip on the same day. Use this when each departure
     * is a distinct vehicle / boat / guide with its own space.
     */
    PER_DEPARTURE,

    /**
     * The seat count is a single pool shared across all of a day's departures. {@code seats} is the allotment for
     * the <em>whole day</em>, drawn down by bookings on any of that day's slots — e.g. {@code seats = 10} means 10
     * seats total for the day, so 6 sold at 09:00 leaves only 4 for 14:00.
     *
     * <p>Live since the seat-reservation epic (2026-09-06, {@code docs/features/seat-reservation.md}): the
     * quoting math subtracts a pooled schedule's supply against the whole day's holds
     * ({@code SoldSeats.Window.heldOn}), never per slot. Mixing pooled and per-departure schedules on one
     * slot is handled conservatively — under-advertised, never oversold — and is best avoided.
     */
    POOLED
}
