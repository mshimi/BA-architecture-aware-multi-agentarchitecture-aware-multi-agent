package com.example.demo.excursionseats.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One order item's claim on seats of one departure while its payment session is open — the hard hold of
 * docs/features/seat-reservation.md. The <strong>order item id is the primary key</strong>: an item claims a
 * departure exactly once, and a retried initiation replaces its own row rather than stacking a second.
 *
 * <p>Unlike a {@link SeatHold} (a paid trip's permanent claim, kept as history), a reservation is transient
 * bookkeeping: it is deleted on handover (the trip hold replaces it in the same transaction), on the order's
 * failure/expiry, or ignored once {@code expiresAt} passes — whichever comes first.
 */
@Entity
@Table(name = "excursion_seat_reservations")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeatReservation {

    @Id
    @Column(name = "order_item_id")
    private UUID orderItemId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    @Column(name = "departure_date", nullable = false)
    private LocalDate departureDate;

    @Column(name = "time_slot", nullable = false, length = 64)
    private String timeSlot;

    @Column(name = "seats", nullable = false)
    private int seats;

    /** Past this instant the claim no longer counts — the payment window plus slack, set at reserve time. */
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    private SeatReservation(UUID orderItemId, UUID orderId, UUID excursionId, LocalDate departureDate,
            String timeSlot, int seats, Instant expiresAt, Instant createdAt) {
        this.orderItemId = orderItemId;
        this.orderId = orderId;
        this.excursionId = excursionId;
        this.departureDate = departureDate;
        this.timeSlot = timeSlot;
        this.seats = seats;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public static SeatReservation claim(UUID orderItemId, UUID orderId, UUID excursionId,
            LocalDate departureDate, String timeSlot, int seats, Instant expiresAt, Instant at) {
        return new SeatReservation(orderItemId, orderId, excursionId, departureDate, timeSlot, seats,
                expiresAt, at);
    }

    public UUID orderItemId() {
        return orderItemId;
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

    public Instant expiresAt() {
        return expiresAt;
    }
}
