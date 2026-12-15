package com.example.demo.analytics.internal.application;

import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import com.example.demo.shared.cron.CronJob;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The visit-log retention sweep ({@code POST /internal/cron/analytics-retention}, daily): drops every
 * {@code excursion_visits} row older than {@code analytics.retention-days}. Raw visits are browsing history —
 * without a window they accumulate personal data indefinitely (finding F6) and every admin report grows with
 * them; 400 days keeps a full year-over-year comparison and nothing more. One bulk delete, idempotent.
 */
@Component
class AnalyticsRetentionJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsRetentionJob.class);

    private final ExcursionVisitRepository visits;
    private final Clock clock;
    private final int retentionDays;

    AnalyticsRetentionJob(ExcursionVisitRepository visits, Clock clock,
            @Value("${analytics.retention-days:400}") int retentionDays) {
        this.visits = visits;
        this.clock = clock;
        this.retentionDays = retentionDays;
    }

    @Override
    public String name() {
        return "analytics-retention";
    }

    @Override
    @Transactional
    public void run() {
        Instant cutoff = clock.instant().minus(Duration.ofDays(retentionDays));
        int dropped = visits.deleteViewedBefore(cutoff);
        if (dropped > 0) {
            log.info("analytics retention: dropped {} visit(s) older than {} days", dropped, retentionDays);
        }
    }
}
