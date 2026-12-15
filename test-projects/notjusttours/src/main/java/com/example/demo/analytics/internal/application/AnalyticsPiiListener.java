package com.example.demo.analytics.internal.application;

import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import com.example.demo.iam.IamEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * GDPR erasure for the analytics side of a deleted account: raw visit rows are browsing history — a userId
 * with what they looked at and when — so on {@code UserDeleted} every visit is detached (userId nulled), the
 * same way the customer module erases its profile. The rows stay: anonymous, they are just view counts.
 * Idempotent — a redelivered event finds zero attributed rows and updates nothing.
 */
@Component
class AnalyticsPiiListener {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsPiiListener.class);

    private final ExcursionVisitRepository visits;

    AnalyticsPiiListener(ExcursionVisitRepository visits) {
        this.visits = visits;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserDeleted event) {
        int detached = visits.detachUser(event.userId());
        if (detached > 0) {
            log.info("Analytics erasure: detached {} visit row(s) from deleted user {}", detached,
                    event.userId());
        }
    }
}
