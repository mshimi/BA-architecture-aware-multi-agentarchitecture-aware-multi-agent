package com.example.demo.catalog.internal.domain.commercials.schedule;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The recurrence rule of a schedule — WHICH dates it runs on, independent of any date bounds (those are the
 * {@link Season}'s job). One embedded value object gathering the {@link PatternKind} and only the data that kind
 * carries; the per-kind consistency is validated <em>here</em>, so the {@link Schedule} never holds a
 * {@code WEEKLY} with no weekdays (or a {@code DAILY} carrying stray dates).
 *
 * <p>Build one via {@link #daily()} / {@link #weekly} / {@link #explicitDates}; {@link #runs} answers only the
 * recurrence question (the {@link Schedule} additionally applies the season and the active flag). Embedded on the
 * schedule — its columns ({@code pattern_kind}, {@code weekdays}, {@code week_interval}, {@code explicit_dates})
 * are declared here.
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pattern {

    /** An arbitrary reference Monday anchoring the "every N weeks" interval so it is deterministic. */
    private static final LocalDate EPOCH_MONDAY = LocalDate.of(1970, 1, 5);

    @Enumerated(EnumType.STRING)
    @Column(name = "pattern_kind", nullable = false)
    private PatternKind kind;

    /** WEEKLY: the weekdays it runs on (empty for every other kind). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "weekdays")
    private List<DayOfWeek> weekdays = new ArrayList<>();

    /** WEEKLY: every N weeks (1 = every week); 1 for every other kind. */
    @Column(name = "week_interval", nullable = false)
    private int interval = 1;

    /** EXPLICIT_DATES: the dates it runs on (empty for every other kind). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "explicit_dates")
    private List<LocalDate> explicitDates = new ArrayList<>();

    private Pattern(PatternKind kind, List<DayOfWeek> weekdays, int interval, List<LocalDate> explicitDates) {
        this.kind = kind;
        this.weekdays = weekdays;
        this.interval = interval;
        this.explicitDates = explicitDates;
    }

    /** Runs on every date. */
    public static Pattern daily() {
        return new Pattern(PatternKind.DAILY, List.of(), 1, List.of());
    }

    /**
     * Runs on a fixed, non-empty set of weekdays; {@code interval} is "every N weeks" (≤ 1 → every week). The
     * weekdays are validated against the kind here — they belong to WEEKLY and only WEEKLY.
     */
    public static Pattern weekly(Collection<DayOfWeek> days, int interval) {
        if (days == null || days.isEmpty()) {
            throw new CommercialsException.InvalidSchedule("a weekly pattern needs at least one weekday");
        }
        List<DayOfWeek> canonical = new ArrayList<>(new TreeSet<>(days)); // ordered Mon→Sun, de-duplicated
        return new Pattern(PatternKind.WEEKLY, canonical, interval <= 0 ? 1 : interval, List.of());
    }

    /** Runs only on a fixed, non-empty set of dates. */
    public static Pattern explicitDates(Collection<LocalDate> dates) {
        if (dates == null || dates.isEmpty()) {
            throw new CommercialsException.InvalidSchedule("an explicit-dates pattern needs at least one date");
        }
        List<LocalDate> canonical = new ArrayList<>(new TreeSet<>(dates));
        return new Pattern(PatternKind.EXPLICIT_DATES, List.of(), 1, canonical);
    }

    /** Whether the recurrence fires on the given date. */
    public boolean runs(LocalDate date) {
        return switch (kind) {
            case DAILY -> true;
            case WEEKLY -> runsWeekly(date);
            case EXPLICIT_DATES -> explicitDates.contains(date);
        };
    }

    private boolean runsWeekly(LocalDate date) {
        if (!weekdays.contains(date.getDayOfWeek())) {
            return false;
        }
        if (interval <= 1) {
            return true;
        }
        long weeks = ChronoUnit.WEEKS.between(EPOCH_MONDAY, date);
        return Math.floorMod(weeks, interval) == 0;
    }

    public PatternKind kind() {
        return kind;
    }

    public List<DayOfWeek> weekdays() {
        return List.copyOf(weekdays);
    }

    public int interval() {
        return interval;
    }

    public List<LocalDate> explicitDates() {
        return List.copyOf(explicitDates);
    }
}
