package com.example.demo.excursionseats.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One trip's claim on seats of one departure — the ledger row. The <strong>trip id is the primary key</strong>:
 * a trip holds seats exactly once, so recording the same {@code TripBooked} twice (event redelivery) collides
 * into the row that already exists and the listener no-ops. Rows are never deleted — a cancellation flips the
 * status to {@code RELEASED} and keeps the row as history (who held what, when, and when it was let go).
 *
 * <p>{@code seats} is the whole party (adults + children — every traveller occupies a seat). The departure is
 * addressed the catalog's way: excursion id + date + canonical {@code "HH:mm"} slot, frozen off the event.
 */
@Entity
@Table(name = "excursion_seat_holds")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeatHold {

    /** Whether the hold still binds seats, or a cancellation gave them back. */
    public enum Status {
        HELD,
        RELEASED
    }

    /** The fulfilment trip that holds the seats — one hold per trip, ever. */
    @Id
    @Column(name = "trip_id")
    private UUID tripId;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    /** The booking reference the world knows the hold under — for ops to trace a count back to bookings. */
    @Column(name = "reference", nullable = false, length = 64)
    private String reference;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    @Column(name = "departure_date", nullable = false)
    private LocalDate departureDate;

    @Column(name = "time_slot", nullable = false, length = 64)
    private String timeSlot;

    @Column(name = "seats", nullable = false)
    private int seats;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private Status status;

    @Column(name = "held_at", nullable = false)
    private Instant heldAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    private SeatHold(UUID tripId, UUID bookingId, String reference, UUID excursionId, LocalDate departureDate,
            String timeSlot, int seats, Instant heldAt) {
        this.tripId = tripId;
        this.bookingId = bookingId;
        this.reference = reference;
        this.excursionId = excursionId;
        this.departureDate = departureDate;
        this.timeSlot = timeSlot;
        this.seats = seats;
        this.status = Status.HELD;
        this.heldAt = heldAt;
    }

    /** A fresh {@code HELD} row for a minted trip — the listener's insert. */
    public static SeatHold held(UUID tripId, UUID bookingId, String reference, UUID excursionId,
            LocalDate departureDate, String timeSlot, int seats, Instant at) {
        return new SeatHold(tripId, bookingId, reference, excursionId, departureDate, timeSlot, seats, at);
    }

    /** Give the seats back — idempotent: releasing a released hold changes nothing. Returns whether it flipped. */
    public boolean release(Instant at) {
        if (status == Status.RELEASED) {
            return false;
        }
        this.status = Status.RELEASED;
        this.releasedAt = at;
        return true;
    }

    public UUID tripId() {
        return tripId;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public LocalDate departureDate() {
        return departureDate;
    }

    public String timeSlot() {
        return timeSlot;
    }

    public int seats() {
        return seats;
    }

    public Status status() {
        return status;
    }
}
