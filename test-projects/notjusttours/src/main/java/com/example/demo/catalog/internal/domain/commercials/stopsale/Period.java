package com.example.demo.catalog.internal.domain.commercials.stopsale;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.kernel.StartTimes;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One closed span of a {@link StopSale}: an inclusive date range ({@code from}..{@code to}) together with its own
 * {@link StartTimes} — the specific start-time slots shut within that range, or empty to shut the whole of each
 * day. A value object; validated at construction ({@code to} not before {@code from}). Persisted as a row of the
 * stop-sale's periods {@code @ElementCollection} (a separate table), so a stop-sale may shut several ranges, each
 * with different slots.
 */
@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Period {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    @Column(name = "period_from", nullable = false)
    private LocalDate from;

    @Column(name = "period_to", nullable = false)
    private LocalDate to;

    /** The closed start times within the range (empty = the whole of each day); a JSON array of "HH:mm". */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "start_times")
    private StartTimes startTimes;

    private Period(LocalDate from, LocalDate to, StartTimes startTimes) {
        this.from = from;
        this.to = to;
        this.startTimes = startTimes;
    }

    /**
     * Build a period from a date range and its (raw) start times: {@code from}/{@code to} are required and
     * {@code to} must not precede {@code from}; the start times are canonicalised by {@link StartTimes#of}.
     */
    public static Period of(LocalDate from, LocalDate to, List<String> startTimes) {
        if (from == null || to == null) {
            throw new CommercialsException.InvalidStopSale("a period needs a start and an end date");
        }
        if (to.isBefore(from)) {
            throw new CommercialsException.InvalidStopSale("a period's end date is before its start date");
        }
        return new Period(from, to, StartTimes.of(startTimes));
    }

    /** Whether this period shuts the given departure: the date is in range and the slot is (or every slot is) closed. */
    public boolean covers(LocalDate date, LocalTime slot) {
        if (date.isBefore(from) || date.isAfter(to)) {
            return false;
        }
        return startTimes.matches(HHMM.format(slot));
    }

    /** Whether this period shuts entire days (no specific slots). */
    public boolean isWholeDay() {
        return startTimes.isEmpty();
    }

    public LocalDate from() {
        return from;
    }

    public LocalDate to() {
        return to;
    }

    public StartTimes startTimes() {
        return startTimes;
    }
}
