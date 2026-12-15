package com.example.demo.analytics.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.analytics.AnalyticsEvent;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * {@link ExcursionVisit#from} clamps the free-text context fields (finding F1): the recording listener runs
 * after the beacon's transaction committed, so an insert failing on an over-long value would poison the event
 * publication into endless redelivery. A truncated tag is a better fact than a lost row.
 */
class ExcursionVisitClampTest {

    private static AnalyticsEvent.ExcursionViewed event(String language, String country) {
        return new AnalyticsEvent.ExcursionViewed(UUID.randomUUID(), null, AnalyticsEvent.VisitorType.GUEST,
                language, null, country, Instant.now());
    }

    @Test
    void overLongLanguageIsTruncatedNotFatal() {
        String poison = "x".repeat(300);
        assertThat(ExcursionVisit.from(event(poison, null)).language()).hasSize(32);
    }

    @Test
    void blankContextReadsAsNull() {
        ExcursionVisit visit = ExcursionVisit.from(event("   ", ""));
        assertThat(visit.language()).isNull();
        assertThat(visit.country()).isNull();
    }

    @Test
    void countryIsTrimmedUppercasedAndClamped() {
        assertThat(ExcursionVisit.from(event("en", " eg ")).country()).isEqualTo("EG");
        assertThat(ExcursionVisit.from(event("en", "not-a-country-code")).country()).hasSize(8);
    }

    @Test
    void ordinaryValuesPassThrough() {
        ExcursionVisit visit = ExcursionVisit.from(event("de-DE", "DE"));
        assertThat(visit.language()).isEqualTo("de-DE");
        assertThat(visit.country()).isEqualTo("DE");
    }
}
