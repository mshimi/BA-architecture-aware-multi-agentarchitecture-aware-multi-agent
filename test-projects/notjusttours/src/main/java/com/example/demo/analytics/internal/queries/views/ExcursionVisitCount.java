package com.example.demo.analytics.internal.queries.views;

import java.util.UUID;

/** How many times one excursion was viewed under the applied filters. */
public record ExcursionVisitCount(UUID excursionId, long visits) {
}
