package com.example.demo.catalog.internal.domain.commercials.schedule;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Defines when an excursion is available and how many seats each of its departures contributes — a standalone
 * entity owning its own id and active lifecycle. An excursion may carry several schedules; their seats add up
 * per {@code (date, slot)}, so the commercials aggregate sums the active schedules to get the allotment.
 *
 * <p>The content is immutable; the only transition is {@link #deactivate()} — schedules are kept, not deleted,
 * so the calendar history survives (deactivating drops this schedule's seats out of the summed allotment).
 * Persistence flattens the sealed {@link Pattern}/{@link Capacity} to a discriminator plus the values that kind
 * carries; {@link #pattern()}/{@link #capacity()} rebuild them on demand. Build via {@link #create}.
 */
@Entity
@Table(name = "excursion_schedules")
@jakarta.persistence.EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Schedule extends AbstractAggregateRoot<Schedule> {

    @Id
    private UUID id;

    /**
     * Optimistic-lock guard (I1). The aggregate is saved by rewriting every part it holds, so an admin editing one
     * part writes back their stale copies of the parts they did not touch — silently reverting a colleague's
     * committed change. With a version the stale write fails instead. { Long} so rows written before the
     * column existed load as null.
     */
    @Version
    @Column(name = "version")
    private Long version;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /** The recurrence rule (kind + its per-kind data), validated as a unit — its columns are declared on the VO. */
    @Embedded
    private Pattern pattern;

    /** The (optional) date window the pattern is bounded to; reads back {@code null} when both ends are absent. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "from", column = @Column(name = "season_from")),
        @AttributeOverride(name = "until", column = @Column(name = "season_until"))
    })
    private Season season;

    /** Departure start times as canonical "HH:mm" strings. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "start_times")
    private List<String> startTimes = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "capacity_kind", nullable = false)
    private CapacityKind capacityKind;

    @Column(name = "seats", nullable = false)
    private int seats;

    /**
     * When a departure may be booked relative to "now": a lead-time cutoff ({@code lead_hours} — a booking must be
     * made at least that many hours before departure) and an optional horizon ({@code horizon_days} — at most that
     * many days ahead; absent = no horizon). One embedded value object owning both bounds' validation.
     */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "leadHours", column = @Column(name = "lead_hours", nullable = false)),
        @AttributeOverride(name = "horizonDays", column = @Column(name = "horizon_days"))
    })
    private BookingWindow booking;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ScheduleStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    /** Who created this row (JPA auditing, the finance pilot's convention); null = a system path. */
    @org.springframework.data.annotation.CreatedBy
    @jakarta.persistence.Column(name = "created_by", updatable = false)
    private java.util.UUID createdBy;

    /**
     * Who last wrote the row. These rows are immutable, so the only post-create write is the lifecycle flip —
     * making this the answer to "who retired it?" whenever the row is inactive/withdrawn.
     */
    @org.springframework.data.annotation.LastModifiedBy
    @jakarta.persistence.Column(name = "updated_by")
    private java.util.UUID updatedBy;


    private Schedule(UUID id, UUID excursionId, Pattern pattern, Season season, Departures departures,
            Capacity capacity, BookingWindow booking) {
        this.id = id;
        this.excursionId = excursionId;
        this.pattern = pattern;
        this.season = season;
        this.startTimes = new ArrayList<>(departures.values());
        this.capacityKind = capacity.kind();
        this.seats = capacity.seats();
        this.booking = booking;
        this.status = ScheduleStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    /**
     * Build a fresh, active schedule (new id) owned by the given excursion. Each attribute is built as a value
     * object enforcing its own invariants (pattern, season, departures, capacity, booking window).
     */
    public static Schedule create(UUID excursionId, ScheduleInput in) {
        if (excursionId == null) {
            throw new CommercialsException.InvalidSchedule("an excursion id is required");
        }
        Pattern pattern = buildPattern(in);
        Season season = new Season(in.seasonFrom(), in.seasonUntil());
        Departures departures = Departures.parse(in.startTimes());
        Capacity capacity = buildCapacity(in.capacity(), in.seats());
        BookingWindow booking = BookingWindow.of(in.leadHours(), in.horizonDays());
        return new Schedule(UUID.randomUUID(), excursionId, pattern, season, departures, capacity, booking);
    }

    // ── construction helpers ──────────────────────────────────────────────────────────────────────────

    private static Pattern buildPattern(ScheduleInput in) {
        // Each factory validates its own per-kind data (weekdays for WEEKLY, dates for EXPLICIT_DATES).
        return switch (in.pattern()) {
            case DAILY -> Pattern.daily();
            case WEEKLY -> Pattern.weekly(in.weekdays(), in.interval());
            case EXPLICIT_DATES -> Pattern.explicitDates(in.dates());
        };
    }

    private static Capacity buildCapacity(CapacityKind kind, int seats) {
        if (seats <= 0) {
            throw new CommercialsException.InvalidSchedule("seats must be positive");
        }
        if (kind == null) {
            throw new CommercialsException.InvalidSchedule("a capacity strategy is required");
        }
        // POOLED is live since the seat-reservation epic (docs/features/seat-reservation.md): the quoting
        // math draws a pooled schedule's seats down against the whole DAY's holds, so the old oversell trap
        // (the full pool advertised on every slot) is gone.
        return kind == CapacityKind.POOLED ? new Capacity.Pooled(seats) : new Capacity.PerDeparture(seats);
    }

    // ── Behaviour ─────────────────────────────────────────────────────────────────────────────────────

    public Pattern pattern() {
        return pattern;
    }

    public Capacity capacity() {
        return capacityKind == CapacityKind.POOLED ? new Capacity.Pooled(seats) : new Capacity.PerDeparture(seats);
    }

    /** The season window; an all-absent (unbounded) season reads back as {@code null}, so default it here. */
    public Season season() {
        return season != null ? season : new Season(null, null);
    }

    public Departures departures() {
        return Departures.parse(startTimes);
    }

    public BookingWindow bookingWindow() {
        return booking;
    }

    /** Whether the excursion runs on the given date: active, in season and the pattern fires. */
    public boolean runs(LocalDate date) {
        return status.isActive() && season().covers(date) && pattern().runs(date);
    }

    /** Whether this schedule yields a departure at the exact {@code (date, slot)}. */
    public boolean produces(LocalDate date, LocalTime slot) {
        return runs(date) && departures().has(slot);
    }

    /** This schedule's base seat contribution for a departure it produces (window-agnostic). */
    public int seats() {
        return seats;
    }

    /**
     * This schedule's bookable seat contribution for {@code (date, slot)} at the instant {@code now} — present
     * only when it produces that departure AND its booking window allows it.
     *
     * <p>{@code zone} is the excursion's effective time zone, which is what turns the wall-clock slot into a real
     * moment. Passing the wrong one moves every lead-time cutoff by the offset between them.
     */
    public OptionalInt seatsFor(LocalDate date, LocalTime slot, Instant now, ZoneId zone) {
        if (!produces(date, slot)) {
            return OptionalInt.empty();
        }
        // The slot is wall time where the excursion departs ("09:00 in Hurghada", "09:00 in Palma") — anchored in
        // the product's own zone, not UTC and not the business's, so the lead-time cutoff closes exactly leadHours
        // before the real local departure (audit A3, and D4 for the zone).
        Instant departure = com.example.demo.shared.domain.time.BusinessTime.instantAt(slot.atDate(date), zone);
        if (!bookingWindow().allowsBooking(now, departure)) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(seats);
    }

    /**
     * Whether this schedule is <strong>open-ended</strong>: active with no horizon and no hard end (no season end,
     * and not an {@code EXPLICIT_DATES} pattern), so its departures never stop being offered. Such a schedule has
     * no last available date.
     */
    public boolean isOpenEnded() {
        return isActive()
                && booking.horizonDays() == null
                && season().until() == null
                && patternKind() != PatternKind.EXPLICIT_DATES;
    }

    /**
     * The latest date this schedule can still yield a departure, anchored at {@code today}: the nearer of its
     * horizon ({@code today + horizonDays}) and its own hard end (season end, or the last date of an
     * {@code EXPLICIT_DATES} pattern), snapped back to the latest date the pattern actually {@link #runs}. Empty
     * when the schedule is inactive, {@link #isOpenEnded() open-ended}, or has no running date on or before that
     * cap (its window is already spent).
     */
    public Optional<LocalDate> lastAvailableDate(LocalDate today) {
        if (!isActive() || isOpenEnded()) {
            return Optional.empty();
        }
        LocalDate cap = availabilityCap(today);
        if (cap == null || cap.isBefore(today)) {
            return Optional.empty();
        }
        for (LocalDate date = cap; !date.isBefore(today); date = date.minusDays(1)) {
            if (runs(date)) {
                return Optional.of(date);
            }
        }
        return Optional.empty();
    }

    /** The nearer of the horizon end and the schedule's own hard end (season / last explicit date); may be null. */
    private LocalDate availabilityCap(LocalDate today) {
        LocalDate horizonEnd = booking.horizonDays() == null ? null : today.plusDays(booking.horizonDays());
        LocalDate seasonEnd = season().until();
        LocalDate explicitEnd = patternKind() == PatternKind.EXPLICIT_DATES
                ? explicitDates().stream().max(Comparator.naturalOrder()).orElse(null)
                : null;
        return Stream.of(horizonEnd, seasonEnd, explicitEnd)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    /** Mark the schedule inactive (no-op if already inactive). Reports whether anything changed. */
    public boolean deactivate() {
        if (!status.isActive()) {
            return false;
        }
        status = ScheduleStatus.INACTIVE;
        deactivatedAt = Instant.now();
        return true;
    }

    // ── Accessors ─────────────────────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public PatternKind patternKind() {
        return pattern.kind();
    }

    public List<DayOfWeek> weekdays() {
        return pattern.weekdays();
    }

    public int interval() {
        return pattern.interval();
    }

    public List<LocalDate> explicitDates() {
        return pattern.explicitDates();
    }

    public List<String> startTimes() {
        return List.copyOf(startTimes);
    }

    public CapacityKind capacityKind() {
        return capacityKind;
    }

    public int leadHours() {
        return booking.leadHours();
    }

    public Optional<Integer> horizonDays() {
        return Optional.ofNullable(booking.horizonDays());
    }

    /** The schedule's lifecycle status (see {@link ScheduleStatus}). */
    public ScheduleStatus status() {
        return status;
    }

    public boolean isActive() {
        return status.isActive();
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deactivatedAt() {
        return deactivatedAt;
    }

    /** The admin who created this row (audited); null for system-created rows. */
    public java.util.UUID createdBy() {
        return createdBy;
    }

    /** The admin who last wrote the row — for these immutable rows, whoever flipped its lifecycle. */
    public java.util.UUID updatedBy() {
        return updatedBy;
    }

}
