package com.example.demo.catalog.internal.domain.commercials.schedule;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Raw input for building a {@link Schedule}. The pattern fields used depend on {@code pattern}: {@code weekdays}
 * (+ optional {@code interval}) for weekly, {@code dates} for explicit dates; daily needs neither. Season bounds
 * are optional; at least one start time and a positive seat count are required; the booking lead time defaults
 * when omitted.
 */
public record ScheduleInput(
        PatternKind pattern,
        Set<DayOfWeek> weekdays,
        int interval,
        List<LocalDate> dates,
        LocalDate seasonFrom,
        LocalDate seasonUntil,
        List<String> startTimes,
        CapacityKind capacity,
        int seats,
        Integer leadHours,
        Integer horizonDays) {

    public ScheduleInput {
        weekdays = weekdays == null ? Set.of() : Set.copyOf(weekdays);
        dates = dates == null ? List.of() : List.copyOf(dates);
        startTimes = startTimes == null ? List.of() : List.copyOf(startTimes);
    }
}
