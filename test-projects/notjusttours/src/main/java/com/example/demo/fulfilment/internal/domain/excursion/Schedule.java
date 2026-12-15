package com.example.demo.fulfilment.internal.domain.excursion;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * When an excursion departs — the date, the slot the customer chose as it was labelled to them, the moment those
 * two resolve to, and the zone that moment is in. Local wall time throughout: an excursion departs at nine where
 * it departs from.
 *
 * <p>The zone is what completes that sentence. {@link #departureAt} alone cannot say when a deadline falls: "48
 * hours before 09:00" is three hours apart in Hurghada and Palma. It is frozen here at purchase, from the quote,
 * so an excursion that later moves city or gains an override cannot shift the deadlines of a trip already paid
 * for.
 */
@Embeddable
public class Schedule {

    /** The day it departs. */
    @Column(name = "departure_date")
    private LocalDate departureDate;

    /** The slot the customer picked, as it was labelled to them. */
    @Column(name = "time_slot", length = 64)
    private String timeSlot;

    /** What date + slot resolve to — what the cancellation math reads. */
    @Column(name = "departure_at")
    private LocalDateTime departureAt;

    /**
     * The IANA zone {@link #departureAt} is wall time in, frozen at purchase.
     *
     * <p>Nullable in the column and never null through {@link #zone()}: bookings sold before zones existed have
     * none, and every one of them was Egypt, which is exactly what the fallback returns. The
     * {@code @ColumnDefault} makes the {@code not null}-free add safe on the populated table and states that fact
     * in the data rather than only in code.
     */
    @Column(name = "zone_id", length = 64)
    @org.hibernate.annotations.ColumnDefault("'Africa/Cairo'")
    private String zoneId;


    // ── the read surface ─────────────────────────────────────────────────────────────────────

    /** The day it departs. */
    public LocalDate departureDate() {
        return departureDate;
    }

    /** The slot the customer picked, as it was labelled to them. */
    public String timeSlot() {
        return timeSlot;
    }

    /** The resolved departure moment — local wall time; {@code null} when the slot never resolved. */
    public LocalDateTime departureAt() {
        return departureAt;
    }

    /**
     * The zone this booking's times are in — the business's own for bookings sold before zones existed, which is
     * the zone those bookings were actually sold on.
     */
    public ZoneId zone() {
        return zoneId == null ? BusinessTime.ZONE : ZoneId.of(zoneId);
    }

    public static Schedule of(LocalDate departureDate, String timeSlot, LocalDateTime departureAt, String zoneId) {
        Schedule schedule = new Schedule();
        schedule.departureDate = departureDate;
        schedule.timeSlot = timeSlot;
        schedule.departureAt = departureAt;
        schedule.zoneId = zoneId;
        return schedule;
    }
}
