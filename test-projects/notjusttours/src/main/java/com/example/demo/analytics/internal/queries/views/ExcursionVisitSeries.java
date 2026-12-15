package com.example.demo.analytics.internal.queries.views;

import java.time.LocalDate;
import java.util.List;

/** Matching views over time: the total plus one count per bucket (day/week/month), oldest first. */
public record ExcursionVisitSeries(long total, List<Bucket> buckets) {

    public record Bucket(LocalDate bucketStart, long visits) {
    }
}
