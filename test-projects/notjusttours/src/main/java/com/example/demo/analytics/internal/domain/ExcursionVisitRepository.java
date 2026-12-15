package com.example.demo.analytics.internal.domain;

import java.util.UUID;

/** Persistence port for {@link ExcursionVisit} — append a view, and fold the raw rows into counts. */
public interface ExcursionVisitRepository {

    ExcursionVisit save(ExcursionVisit visit);

    /** How many times an excursion has been viewed. */
    long countByExcursion(UUID excursionId);

    /** Drop every visit older than the cutoff (the retention sweep); returns how many rows went. */
    int deleteViewedBefore(java.time.Instant cutoff);

    /**
     * Detach a deleted account from its browsing history: null the {@code userId} on every visit row
     * (GDPR erasure). The rows themselves stay — anonymous, they are still view counts; attributed, they
     * were the privacy liability. Returns how many rows were detached.
     */
    int detachUser(UUID userId);
}
