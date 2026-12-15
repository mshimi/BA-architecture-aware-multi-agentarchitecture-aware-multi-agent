package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.queries.views.StopSaleRow;
import com.example.demo.shared.Page;
import org.springframework.stereotype.Component;

/**
 * Assembles {@link StopSaleView}s from a catalog {@link StopSaleRow}. Like {@link ScheduleViewMapper} there is no
 * cross-module enrichment; each {@link StopSaleRow.PeriodRow} becomes a {@link StopSaleView.Period} with a derived
 * {@code wholeDay} flag (no start-time slots = the whole of each day, and the empty slot list is then omitted).
 */
@Component
public class StopSaleViewMapper {

    /** A page of stop-sale views from the queries-layer rows (Spring page → the shared {@code {items,page,size,total}}). */
    public Page<StopSaleView> toPage(org.springframework.data.domain.Page<StopSaleRow> rows) {
        return new Page<>(
                rows.getContent().stream().map(StopSaleViewMapper::toView).toList(),
                rows.getNumber(), rows.getSize(), rows.getTotalElements());
    }

    /** A single stop-sale view from its row (periods mapped with a derived {@code wholeDay}; {@code active} = its status is ACTIVE). */
    public static StopSaleView toView(StopSaleRow row) {
        return StopSaleView.builder()
                .id(row.id())
                .excursionId(row.excursionId())
                .reason(row.reason())
                .periods(row.periods().stream().map(StopSaleViewMapper::toPeriod).toList())
                .status(row.status())
                .active(row.status() == null ? null : row.status().isActive())
                .createdAt(row.createdAt())
                .deactivatedAt(row.deactivatedAt())
                .createdBy(row.createdBy())
                // On immutable rows the last writer is whoever lifted it — meaningful only once lifted.
                .retiredBy(row.deactivatedAt() != null ? row.updatedBy() : null)
                .build();
    }

    private static StopSaleView.Period toPeriod(StopSaleRow.PeriodRow p) {
        boolean wholeDay = p.startTimes() == null || p.startTimes().isEmpty();
        return new StopSaleView.Period(p.from(), p.to(), wholeDay ? null : p.startTimes(), wholeDay);
    }
}