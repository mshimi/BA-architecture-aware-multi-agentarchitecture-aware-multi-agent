package com.example.demo.analytics.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.analytics.internal.domain.ExcursionVisit;
import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The retention sweep drops only rows older than {@code analytics.retention-days} (default 400): visits are
 * browsing history and must not accumulate indefinitely (finding F6), but the comparison window stays intact.
 */
@SpringBootTest
class AnalyticsRetentionJobIntegrationTest {

    @Autowired
    ExcursionVisitRepository visits;

    @Autowired
    AnalyticsRetentionJob job;

    @Test
    @Transactional
    void dropsOnlyVisitsBeyondTheRetentionWindow() {
        UUID excursion = UUID.randomUUID();
        ExcursionVisit ancient = ExcursionVisit.from(new AnalyticsEvent.ExcursionViewed(
                excursion, null, AnalyticsEvent.VisitorType.GUEST, "en", null, "DE",
                Instant.now().minus(Duration.ofDays(500))));
        ExcursionVisit fresh = ExcursionVisit.from(new AnalyticsEvent.ExcursionViewed(
                excursion, null, AnalyticsEvent.VisitorType.GUEST, "en", null, "DE", Instant.now()));
        visits.save(ancient);
        visits.save(fresh);

        job.run();

        assertThat(visits.countByExcursion(excursion)).isEqualTo(1);
    }
}
