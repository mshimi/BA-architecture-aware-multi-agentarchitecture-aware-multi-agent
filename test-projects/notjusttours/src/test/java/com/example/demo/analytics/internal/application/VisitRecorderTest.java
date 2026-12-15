package com.example.demo.analytics.internal.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.analytics.internal.domain.ExcursionVisit;
import com.example.demo.analytics.internal.domain.ExcursionVisitRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The listener maps a published {@link AnalyticsEvent.ExcursionViewed} into a saved visit row, field for field. */
class VisitRecorderTest {

    @Test
    void recordsTheViewAsAVisitRow() {
        CapturingRepository repository = new CapturingRepository();
        VisitRecorder recorder = new VisitRecorder(repository);
        UUID excursion = UUID.randomUUID();
        UUID user = UUID.randomUUID();

        recorder.on(new AnalyticsEvent.ExcursionViewed(excursion, user, AnalyticsEvent.VisitorType.CUSTOMER,
                "en", AnalyticsEvent.DeviceType.MOBILE, "EG"));

        assertThat(repository.saved).singleElement().satisfies(visit -> {
            assertThat(visit.excursionId()).isEqualTo(excursion);
            assertThat(visit.userId()).isEqualTo(user);
            assertThat(visit.visitorType()).isEqualTo(AnalyticsEvent.VisitorType.CUSTOMER);
            assertThat(visit.language()).isEqualTo("en");
            assertThat(visit.device()).isEqualTo(AnalyticsEvent.DeviceType.MOBILE);
            assertThat(visit.country()).isEqualTo("EG");
        });
    }

    private static final class CapturingRepository implements ExcursionVisitRepository {
        private final List<ExcursionVisit> saved = new ArrayList<>();

        @Override
        public ExcursionVisit save(ExcursionVisit visit) {
            saved.add(visit);
            return visit;
        }

        @Override
        public long countByExcursion(UUID excursionId) {
            return saved.stream().filter(v -> v.excursionId().equals(excursionId)).count();
        }

        @Override
        public int deleteViewedBefore(java.time.Instant cutoff) {
            int before = saved.size();
            saved.removeIf(v -> v.viewedAt().isBefore(cutoff));
            return before - saved.size();
        }

        @Override
        public int detachUser(UUID userId) {
            return 0; // not exercised here
        }
    }
}
