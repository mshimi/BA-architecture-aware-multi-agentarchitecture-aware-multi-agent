package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.queries.views.ScheduleRow;
import com.example.demo.shared.Page;
import org.springframework.stereotype.Component;

/**
 * Assembles {@link ScheduleView}s from a catalog {@link ScheduleRow}. Unlike {@link ExcursionViewMapper}, a
 * schedule references nothing outside catalog, so there is no cross-module enrichment — it is a straight field
 * copy plus the derived {@code active} flag. Kept in the web layer (not {@code internal/queries}) so the read
 * side stays row-only, matching the excursion design.
 */
@Component
public class ScheduleViewMapper {

    /** A page of schedule views from the queries-layer rows (Spring page → the shared {@code {items,page,size,total}}). */
    public Page<ScheduleView> toPage(org.springframework.data.domain.Page<ScheduleRow> rows) {
        return new Page<>(
                rows.getContent().stream().map(ScheduleViewMapper::toView).toList(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements());
    }

    /** A single schedule view from its row (the derived {@code active} = its status is ACTIVE). */
    public static ScheduleView toView(ScheduleRow row) {
        return ScheduleView.builder()
                .id(row.id())
                .excursionId(row.excursionId())
                .patternKind(row.patternKind())
                .weekdays(row.weekdays())
                .interval(row.interval())
                .explicitDates(row.explicitDates())
                .seasonFrom(row.seasonFrom())
                .seasonUntil(row.seasonUntil())
                .startTimes(row.startTimes())
                .capacityKind(row.capacityKind())
                .seats(row.seats())
                .leadHours(row.leadHours())
                .horizonDays(row.horizonDays())
                .status(row.status())
                .active(row.status() == null ? null : row.status().isActive())
                .createdAt(row.createdAt())
                .deactivatedAt(row.deactivatedAt())
                .createdBy(row.createdBy())
                // On immutable rows the last writer is whoever retired it — meaningful only once retired.
                .retiredBy(row.deactivatedAt() != null ? row.updatedBy() : null)
                .build();
    }
}