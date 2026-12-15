package com.example.demo.analytics.internal.queries;

import com.example.demo.analytics.internal.queries.views.ExcursionVisitReport;
import com.example.demo.analytics.internal.queries.views.ExcursionVisitSeries;
import com.example.demo.shared.annotations.Queries;

/**
 * The analytics read side — the query facade over the recorded storefront visits. Returns folded report views (never
 * raw rows). One read for now: the excursion-visit report for a {@link AnalyticsFilter}.
 */
@Queries
public class AnalyticsQueries {

    private final AnalyticsVisitJooqRepository visits;

    AnalyticsQueries(AnalyticsVisitJooqRepository visits) {
        this.visits = visits;
    }

    /** Total matching views + the per-excursion breakdown (most-viewed first) for the filter. */
    public ExcursionVisitReport excursionVisits(AnalyticsFilter filter) {
        return new ExcursionVisitReport(visits.totalVisits(filter), visits.countsByExcursion(filter));
    }

    /** Matching views over time. {@code bucket} ∈ day/week/month — validated at the controller. */
    public ExcursionVisitSeries visitSeries(AnalyticsFilter filter, String bucket) {
        return new ExcursionVisitSeries(visits.totalVisits(filter), visits.visitSeries(filter, bucket));
    }
}
