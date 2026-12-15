package com.example.demo.analytics.internal.queries.views;

import java.util.List;

/**
 * The excursion-visit report for a filter: {@code total} views matched, plus the per-excursion breakdown
 * ({@code byExcursion}) ranked most-viewed first.
 */
public record ExcursionVisitReport(long total, List<ExcursionVisitCount> byExcursion) {
}
