package com.example.demo.analytics.internal.web;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.analytics.internal.queries.AnalyticsFilter;
import com.example.demo.analytics.internal.queries.AnalyticsQueries;
import com.example.demo.analytics.internal.queries.views.ExcursionVisitReport;
import com.example.demo.analytics.internal.queries.views.ExcursionVisitSeries;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin read API for storefront analytics ({@code /api/admin/analytics/**}, ROLE_ADMIN via the global admin rule).
 * Reads the recorded excursion views; the recording itself is event-only (nothing is written here).
 */
@RestController
@RequestMapping("/api/admin/analytics")
class AnalyticsAdminController {

    private final AnalyticsQueries queries;

    AnalyticsAdminController(AnalyticsQueries queries) {
        this.queries = queries;
    }

    /**
     * Excursion-visit report: total matching views + the per-excursion breakdown (most-viewed first). All filters are
     * optional — narrow by excursion, a UTC date range ({@code from}/{@code to}, inclusive), visitor type, device or
     * country; {@code limit} caps the breakdown.
     */
    @GetMapping("/excursion-visits")
    ExcursionVisitReport excursionVisits(
            @RequestParam(required = false) UUID excursionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) AnalyticsEvent.VisitorType visitorType,
            @RequestParam(required = false) AnalyticsEvent.DeviceType device,
            @RequestParam(required = false) String country,
            @RequestParam(required = false) Integer limit) {
        return queries.excursionVisits(AnalyticsFilter.builder()
                .excursionId(excursionId)
                .dateRange(from, to)
                .visitorType(visitorType)
                .device(device)
                .country(country)
                .limit(limit)
                .build());
    }

    /** The same filter vocabulary, folded into a time series for charting ({@code bucket}: DAY/WEEK/MONTH). */
    @GetMapping("/excursion-visits/series")
    ExcursionVisitSeries visitSeries(
            @RequestParam(required = false) UUID excursionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) AnalyticsEvent.VisitorType visitorType,
            @RequestParam(required = false) AnalyticsEvent.DeviceType device,
            @RequestParam(required = false) String country,
            @RequestParam(defaultValue = "DAY") String bucket) {
        String unit = bucket.toLowerCase(Locale.ROOT);
        if (!Set.of("day", "week", "month").contains(unit)) {
            throw new IllegalArgumentException("bucket must be DAY, WEEK or MONTH");
        }
        return queries.visitSeries(AnalyticsFilter.builder()
                .excursionId(excursionId)
                .dateRange(from, to)
                .visitorType(visitorType)
                .device(device)
                .country(country)
                .build(), unit);
    }
}
