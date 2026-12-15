package com.example.demo.iam.internal.queries.cleanup;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.internal.domain.cleanup.CleanupWindow;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CleanupCandidateRepositoryTest {

    private static final Instant NOW = Instant.parse("2000-09-16T10:00:00Z");
    private static final CleanupWindow WINDOW = new CleanupWindow(NOW, 168, 24);

    @Autowired CleanupCandidateRepository candidates;
    @Autowired JdbcTemplate jdbc;

    @Test
    void filtersIdentityAndTimeAndKeepsBothTimeBoundaries() {
        UUID oldest = seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdFrom());
        UUID newest = seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdThrough());
        seed("CUSTOMER", "EMAIL", "ACTIVE", WINDOW.createdFrom());
        seed("ADMIN", "EMAIL", "PENDING_VERIFICATION", WINDOW.createdFrom());
        seed("CUSTOMER", "GOOGLE", "PENDING_VERIFICATION", WINDOW.createdFrom());
        seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdFrom().minusSeconds(1));
        seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdThrough().plusSeconds(1));
        seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION", null);

        UUID linked = seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdFrom());
        jdbc.update("""
                insert into user_credentials (id, user_id, signup_source)
                values (?, ?, 'GOOGLE')
                """, UUID.randomUUID(), linked);

        var first = candidates.search(WINDOW, 0, 1);
        var second = candidates.search(WINDOW, 1, 1);
        assertThat(first.total()).isEqualTo(2);
        assertThat(first.items()).extracting(CleanupCandidateRepository.Candidate::id)
                .containsExactly(newest);
        assertThat(second.items()).extracting(CleanupCandidateRepository.Candidate::id)
                .containsExactly(oldest);
    }

    @Test
    void scansAllMatchesWithoutRepeatingTheCursorRow() {
        UUID one = seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdFrom());
        UUID two = seed("CUSTOMER", "EMAIL", "PENDING_VERIFICATION",
                WINDOW.createdThrough());

        var first = candidates.scan(WINDOW, null, 1);
        var second = candidates.scan(WINDOW, first.getFirst().id(), 1);
        assertThat(first).hasSize(1);
        assertThat(second).hasSize(1);
        assertThat(java.util.List.of(first.getFirst().id(), second.getFirst().id()))
                .containsExactlyInAnyOrder(one, two);
        assertThat(candidates.scan(WINDOW, second.getFirst().id(), 1)).isEmpty();
    }

    private UUID seed(String role, String source, String state, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Cleanup test', 0, ?, ?, ?, 0)
                """, id, id + "@example.invalid", role, source, state);
        jdbc.update("""
                insert into customer_profiles (user_id, created_at, version)
                values (?, ?, 0)
                """, id, createdAt == null ? null
                        : OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC));
        return id;
    }
}
