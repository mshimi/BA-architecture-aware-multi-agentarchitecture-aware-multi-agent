package com.example.demo.iam.internal.application.cleanup;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CleanupProtectionChecksIntegrationTest {

    @Autowired CleanupProtectionChecks checks;
    @Autowired JdbcTemplate jdbc;

    @Test
    void combinesAllRegisteredModulesAgainstTheDatabase() {
        UUID unused = seedAccount(true);
        UUID protectedAccount = seedAccount(true);
        UUID missingProfile = seedAccount(false);
        jdbc.update("""
                insert into customer_favorites
                    (id, user_id, user_role, excursion_id, liked_at)
                values (?, ?, 'CUSTOMER', 'cleanup-test', current_timestamp)
                """, UUID.randomUUID(), protectedAccount);
        jdbc.update("""
                insert into admins
                    (user_id, status, permissions, created_at, updated_at, revoked_at, version)
                values (?, 'REVOKED', '[]'::jsonb, current_timestamp,
                        current_timestamp, current_timestamp, 0)
                """, protectedAccount);

        assertThat(checks.blockingReasons(Set.of(unused, protectedAccount, missingProfile)))
                .isEqualTo(Map.of(
                        unused, Set.of(),
                        protectedAccount, Set.of("ADMIN_HISTORY", "FAVORITES_HISTORY"),
                        missingProfile, Set.of("CUSTOMER_PROFILE_MISSING")));
    }

    private UUID seedAccount(boolean profile) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Cleanup test', 0, 'CUSTOMER', 'EMAIL',
                        'PENDING_VERIFICATION', 0)
                """, id, id + "@example.invalid");
        if (profile) {
            jdbc.update("""
                    insert into customer_profiles (user_id, created_at, version)
                    values (?, current_timestamp, 0)
                    """, id);
        }
        return id;
    }
}
