package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleStatus;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Read-side row for a commercials schedule — the raw projection of an {@code excursion_schedules} row (produced
 * by {@code ScheduleViewJooqRepository}), before the web mapper turns it into a {@code ScheduleView}. Mirrors
 * {@code ExcursionRow}'s role: a queries-layer read model carrying the schedule's own fields (no cross-module
 * enrichment — a schedule references nothing outside catalog). The recurrence pattern is flattened to
 * {@code patternKind} + the data that kind carries ({@code weekdays}/{@code interval} for WEEKLY,
 * {@code explicitDates} for EXPLICIT_DATES); the season and booking window are flattened to their bounds.
 */
public record ScheduleRow(
        UUID id,
        UUID excursionId,
        PatternKind patternKind,
        List<DayOfWeek> weekdays,
        Integer interval,
        List<LocalDate> explicitDates,
        LocalDate seasonFrom,
        LocalDate seasonUntil,
        List<String> startTimes,
        CapacityKind capacityKind,
        Integer seats,
        Integer leadHours,
        Integer horizonDays,
        ScheduleStatus status,
        Instant createdAt,
        Instant deactivatedAt,
        UUID createdBy,
        UUID updatedBy) {
}