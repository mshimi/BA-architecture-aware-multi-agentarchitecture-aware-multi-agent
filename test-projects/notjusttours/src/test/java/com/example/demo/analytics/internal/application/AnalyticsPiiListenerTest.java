package com.example.demo.analytics.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.analytics.internal.domain.ExcursionVisit;
import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import com.example.demo.iam.IamEvent;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.Scenario;

/**
 * The analytics side of account erasure, through the real async listener: a deleted user's visit rows lose
 * their attribution but stay as anonymous view counts, and other users' attribution survives.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
class AnalyticsPiiListenerTest {

    @Autowired
    ExcursionVisitRepository visits;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void detachesTheDeletedUsersVisitsButKeepsTheRowsAndEverybodyElses(Scenario scenario) {
        UUID deleted = UUID.randomUUID();
        UUID bystander = UUID.randomUUID();
        UUID excursion = UUID.randomUUID();
        visits.save(ExcursionVisit.from(viewed(excursion, deleted)));
        visits.save(ExcursionVisit.from(viewed(excursion, deleted)));
        visits.save(ExcursionVisit.from(viewed(excursion, bystander)));

        scenario.publish(new IamEvent.UserDeleted(deleted))
                .andWaitForStateChange(() -> countForUser(deleted), count -> count == 0)
                .andVerify(ignored -> {
                    assertThat(countForUser(bystander)).isEqualTo(1);
                    // The rows themselves stay — anonymous, they are still view counts.
                    assertThat(visits.countByExcursion(excursion)).isEqualTo(3);
                });
    }

    private static AnalyticsEvent.ExcursionViewed viewed(UUID excursionId, UUID userId) {
        return new AnalyticsEvent.ExcursionViewed(excursionId, userId, AnalyticsEvent.VisitorType.CUSTOMER,
                "en", AnalyticsEvent.DeviceType.WEB, "DE");
    }

    private Integer countForUser(UUID userId) {
        return jdbc.queryForObject("select count(*) from excursion_visits where user_id = ?", Integer.class,
                userId);
    }
}
