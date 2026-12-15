package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Body for opening (registering) a schedule. The pattern fields used depend on {@code pattern}: {@code weekdays}
 * (+ optional {@code interval}) for WEEKLY, {@code dates} for EXPLICIT_DATES; DAILY needs neither. Season bounds
 * are optional; {@code leadHours} defaults when omitted.
 *
 * <p>Friendly first-pass validation: required fields, per-field ranges ({@code seats} / {@code interval} positive,
 * {@code leadHours} / {@code horizonDays} not negative), the {@code HH:mm} start-time format, and the
 * pattern-specific / cross-field rules (weekdays only for WEEKLY, dates only for EXPLICIT_DATES, and a season end
 * not before its start). The domain ({@code Schedule.create}) still enforces the full invariants. A class (not a
 * record) so it can carry the {@code @AssertTrue} cross-field checks alongside the field constraints; deserialized
 * and accessed exactly like the record it replaced (all-args constructor + same accessor names).
 */
public class OpenScheduleRequest {

    @NotNull(message = "pattern is required")
    private final PatternKind pattern;

    private final Set<DayOfWeek> weekdays;

    @Positive(message = "interval must be positive")
    private final Integer interval;

    private final List<LocalDate> dates;

    private final LocalDate seasonFrom;

    private final LocalDate seasonUntil;

    @NotEmpty(message = "at least one start time is required")
    private final List<@Pattern(regexp = "^([01][0-9]|2[0-3]):[0-5][05]$",
            message = "each start time must be HH:mm with minutes in 5-minute steps (00, 05, ..., 55)") String> startTimes;

    @NotNull(message = "capacity strategy is required")
    private final CapacityKind capacity;

    /** Boxed, not {@code int}: Jackson refuses a missing primitive creator arg — absence must reach @NotNull instead. */
    @NotNull(message = "seats is required")
    @Positive(message = "seats must be positive")
    private final Integer seats;

    @PositiveOrZero(message = "leadHours must not be negative")
    private final Integer leadHours;

    @PositiveOrZero(message = "horizonDays must not be negative")
    private final Integer horizonDays;

    public OpenScheduleRequest(PatternKind pattern, Set<DayOfWeek> weekdays, Integer interval, List<LocalDate> dates,
            LocalDate seasonFrom, LocalDate seasonUntil, List<String> startTimes, CapacityKind capacity, Integer seats,
            Integer leadHours, Integer horizonDays) {
        this.pattern = pattern;
        this.weekdays = weekdays;
        this.interval = interval;
        this.dates = dates;
        this.seasonFrom = seasonFrom;
        this.seasonUntil = seasonUntil;
        this.startTimes = startTimes;
        this.capacity = capacity;
        this.seats = seats;
        this.leadHours = leadHours;
        this.horizonDays = horizonDays;
    }

    // ── Accessors (record-style, so callers stay unchanged) ─────────────────────────────────────────────

    public PatternKind pattern() {
        return pattern;
    }

    public Set<DayOfWeek> weekdays() {
        return weekdays;
    }

    public Integer interval() {
        return interval;
    }

    public List<LocalDate> dates() {
        return dates;
    }

    public LocalDate seasonFrom() {
        return seasonFrom;
    }

    public LocalDate seasonUntil() {
        return seasonUntil;
    }

    public List<String> startTimes() {
        return startTimes;
    }

    public CapacityKind capacity() {
        return capacity;
    }

    public Integer seats() {
        return seats;
    }

    public Integer leadHours() {
        return leadHours;
    }

    public Integer horizonDays() {
        return horizonDays;
    }

    // ── Cross-field / pattern-specific validation ───────────────────────────────────────────────────────

    /** Weekdays belong to WEEKLY only, and WEEKLY needs at least one. */
    @AssertTrue(message = "weekdays are only for a WEEKLY pattern, and WEEKLY requires at least one weekday")
    public boolean isWeekdaysConsistent() {
        if (pattern == null) {
            return true; // @NotNull already reports the missing pattern
        }
        boolean hasWeekdays = weekdays != null && !weekdays.isEmpty();
        return pattern == PatternKind.WEEKLY ? hasWeekdays : !hasWeekdays;
    }

    /** Explicit dates belong to EXPLICIT_DATES only, and it needs at least one. */
    @AssertTrue(message = "dates are only for an EXPLICIT_DATES pattern, and it requires at least one date")
    public boolean isDatesConsistent() {
        if (pattern == null) {
            return true;
        }
        boolean hasDates = dates != null && !dates.isEmpty();
        return pattern == PatternKind.EXPLICIT_DATES ? hasDates : !hasDates;
    }

    /** A season end must not fall before its start (when both are given). */
    @AssertTrue(message = "seasonUntil must not be before seasonFrom")
    public boolean isSeasonRangeValid() {
        return seasonFrom == null || seasonUntil == null || !seasonUntil.isBefore(seasonFrom);
    }
}