package com.example.demo.analytics.internal.application;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.analytics.internal.domain.ExcursionVisit;
import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The module's sole behaviour: react to storefront {@link AnalyticsEvent}s and persist them.
 * {@code @ApplicationModuleListener} — async, own transaction, after commit — so recording a visit never blocks or
 * fails the request that triggered it.
 */
@Component
class VisitRecorder {

    private final ExcursionVisitRepository visits;

    VisitRecorder(ExcursionVisitRepository visits) {
        this.visits = visits;
    }

    @ApplicationModuleListener
    void on(AnalyticsEvent.ExcursionViewed event) {
        visits.save(ExcursionVisit.from(event));
    }
}
