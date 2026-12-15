package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.admin.internal.infrastructure.AdminCleanupParticipant;
import com.example.demo.analytics.internal.infrastructure.AnalyticsCleanupParticipant;
import com.example.demo.iam.UnverifiedAccountCleanupParticipant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class AdminAnalyticsCleanupTest {

    @Autowired AdminCleanupParticipant admins;
    @Autowired AnalyticsCleanupParticipant analytics;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "REVOKED"})
    void protectsAdminRecordsEvenWhenIdentityHasCustomerRole(String status) {
        UUID owner = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Cleanup test', 0, 'CUSTOMER', 'EMAIL',
                        'PENDING_VERIFICATION', 0)
                """, owner, owner + "@example.invalid");
        jdbc.update("""
                insert into admins
                    (user_id, status, permissions, created_at, updated_at, revoked_at, version)
                values (?, ?, '[]'::jsonb, current_timestamp, current_timestamp,
                        case when ? then current_timestamp else null end, 0)
                """, owner, status, status.equals("REVOKED"));
        assertProtected(admins, owner, "ADMIN_HISTORY");
    }

    @ParameterizedTest
    @ValueSource(strings = {"GUEST", "CUSTOMER", "SUPPLIER", "ADMIN"})
    void protectsHistoricalVisitsRegardlessOfRecordedVisitorType(String visitorType) {
        UUID owner = UUID.randomUUID();
        seedVisit(owner, visitorType);
        assertProtected(analytics, owner, "VISIT_HISTORY");
    }

    @Test
    void anonymousVisitsDoNotBlockUnrelatedAccounts() {
        seedVisit(null, "GUEST");
        UUID owner = UUID.randomUUID();
        assertThat(analytics.blockingReasons(Set.of(owner)))
                .isEqualTo(Map.of(owner, Set.<String>of()));
    }

    @Test
    void acceptsEmptyBatches() {
        assertThat(admins.blockingReasons(Set.of())).isEmpty();
        assertThat(analytics.blockingReasons(Set.of())).isEmpty();
    }

    private void assertProtected(UnverifiedAccountCleanupParticipant participant,
                                 UUID owner, String reason) {
        UUID emptyOwner = UUID.randomUUID();
        Set<UUID> ids = Set.of(owner, emptyOwner);
        var expected = Map.of(owner, Set.of(reason), emptyOwner, Set.<String>of());
        assertThat(participant.blockingReasons(ids)).isEqualTo(expected);
        assertThat(participant.blockingReasons(Set.of(emptyOwner)))
                .isEqualTo(Map.of(emptyOwner, Set.<String>of()));
        participant.deleteSignupData(owner);
        assertThat(participant.blockingReasons(ids)).isEqualTo(expected);
    }

    private void seedVisit(UUID owner, String visitorType) {
        jdbc.update("""
                insert into excursion_visits
                    (id, excursion_id, user_id, visitor_type, viewed_at)
                values (?, ?, ?, ?, timestamp with time zone '2000-01-01 00:00:00+00')
                """, UUID.randomUUID(), UUID.randomUUID(), owner, visitorType);
    }
}
