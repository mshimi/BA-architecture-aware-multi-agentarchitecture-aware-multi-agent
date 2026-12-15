package com.example.demo.catalog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * The hard seat hold at payment initiation (docs/features/seat-reservation.md) — the SPI the cart claims
 * seats through while a payment session is open. Catalog-owned like {@link SoldSeatsProvider} and for the
 * same anti-cycle reason; implemented by the {@code excursionseats} ledger, {@code ObjectProvider}-optional
 * (no bean ⇒ the pre-epic soft-check behavior).
 *
 * <p><strong>The atomicity contract.</strong> The implementation never computes availability — supply math
 * stays in the catalog. Instead the caller serializes: {@link #lock} takes transaction-scoped advisory
 * locks per (excursion, day), then the caller re-reads remaining seats (which subtract holds AND active
 * reservations), then {@link #reserve} inserts. Two initiations racing for the last seats collide on the
 * lock; the loser's re-read sees the winner's committed claim. Every method requires an open transaction.
 *
 * <p>Active (unexpired) reservations count as held seats in every {@link SoldSeatsProvider} read, so the
 * calendar, the booking quote and the initiation re-check all see them with no extra plumbing. Rows die by
 * expiry ({@code expiresAt}, the payment window plus slack) or by the lifecycle listeners (paid → the trip
 * hold replaces the claim in one transaction; failed / expired / superseded orders release).
 */
public interface SeatReservations {

    /**
     * Serialize against every other reserver of these departure-days: transaction-scoped advisory locks,
     * acquired in a deterministic order (the implementation sorts) so concurrent multi-line orders cannot
     * deadlock. Day-level on purpose — a POOLED schedule shares one pool across the day's slots.
     */
    void lock(Collection<DepartureDay> days);

    /**
     * Drop the order's standing reservations — the re-entrancy step: a retried initiation must not count
     * its own previous claim against itself. Call under {@link #lock}, before re-reading remaining seats.
     */
    void releaseForOrder(UUID orderId);

    /** Insert the order's claims, valid until {@code expiresAt}. Call under {@link #lock}, after the re-read. */
    void reserve(UUID orderId, List<Claim> claims, Instant expiresAt);

    /** One departure-day to serialize on. */
    record DepartureDay(UUID excursionId, LocalDate date) {
    }

    /** One order line's claim on one departure. */
    record Claim(UUID orderItemId, UUID excursionId, LocalDate date, String timeSlot, int seats) {
    }
}
