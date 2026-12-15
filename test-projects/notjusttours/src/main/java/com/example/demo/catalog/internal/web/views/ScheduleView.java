package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.Builder;

/**
 * Presentation view of a commercials {@code Schedule} for the admin portal — when an excursion runs and how many
 * seats each departure contributes. The recurrence is flattened from the {@code Pattern}: {@link #patternKind}
 * plus the data that kind carries ({@link #weekdays} + {@link #interval} for WEEKLY, {@link #explicitDates} for
 * EXPLICIT_DATES). The optional season ({@link #seasonFrom} / {@link #seasonUntil}) bounds the pattern, and the
 * booking window is flattened to {@link #leadHours} + optional {@link #horizonDays}. {@code @JsonInclude(NON_NULL)}
 * omits any unset field.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ScheduleView(
        // ── Identity ──
        UUID id,
        UUID excursionId,

        // ── Pattern (recurrence) ──
        PatternKind patternKind,
        List<DayOfWeek> weekdays,
        Integer interval,
        List<LocalDate> explicitDates,

        // ── Season (optional date bounds) ──
        LocalDate seasonFrom,
        LocalDate seasonUntil,

        // ── Departures / capacity ──
        List<String> startTimes,
        CapacityKind capacityKind,
        Integer seats,

        // ── Booking window ──
        Integer leadHours,
        Integer horizonDays,

        // ── Lifecycle / audit ──
        ScheduleStatus status,
        Boolean active,
        Instant createdAt,
        Instant deactivatedAt,
        /** Who opened the schedule (admin user id); null on rows written before the audit columns existed. */
        UUID createdBy,
        /** Who closed (retired) it — only present on retired rows. */
        UUID retiredBy) {
}
