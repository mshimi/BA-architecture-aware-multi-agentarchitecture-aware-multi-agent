package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.iam.SessionRevocation;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.security.TokenService;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SessionRevocationRemovalTest {

    @Autowired UserRepository users;
    @Autowired EntityManager entities;
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtEncoder encoder;
    @Autowired JwtDecoder decoder;
    @Autowired TokenService tokens;

    private final MutableClock clock = new MutableClock();
    private SessionRevocationService sessions;

    @BeforeEach
    void setUp() {
        sessions = new SessionRevocationService(users, entities, clock);
    }

    @Test
    void distinguishesPermanentRemovalFromLiveAndUnknownAccounts() {
        UUID live = seed();
        UUID removed = seed();
        jdbc.update("delete from users where id = ?", removed);

        assertThat(sessions.state(live)).isEqualTo(new SessionRevocation.State(null, false));
        assertThat(sessions.state(UUID.randomUUID())).isEqualTo(new SessionRevocation.State(null, false));
        assertThat(sessions.state(null)).isEqualTo(new SessionRevocation.State(null, false));
        assertThat(sessions.state(removed)).isEqualTo(new SessionRevocation.State(null, true));
        assertThat(sessions.sessionsNotBefore(removed)).isEmpty();
    }

    @Test
    void aCachedLiveAccountBecomesRemovedAtTheThirtySecondBoundary() {
        UUID id = seed();
        assertThat(sessions.state(id).permanentlyRemoved()).isFalse();
        jdbc.update("delete from users where id = ?", id);

        clock.advance(Duration.ofSeconds(29));
        assertThat(sessions.state(id).permanentlyRemoved()).isFalse();
        clock.advance(Duration.ofSeconds(1));
        assertThat(sessions.state(id)).isEqualTo(new SessionRevocation.State(null, true));
        clock.advance(Duration.ofMinutes(1));
        assertThat(sessions.state(id).permanentlyRemoved()).isTrue();
    }

    @Test
    void theExistingCutLookupAndRemovalCheckShareOneCache() {
        UUID id = seed();
        assertThat(sessions.sessionsNotBefore(id)).isEmpty();
        Instant cut = clock.instant().minusSeconds(10);
        jdbc.update("update users set sessions_not_before = ? where id = ?",
                java.sql.Timestamp.from(cut), id);

        assertThat(sessions.state(id).sessionsNotBefore()).isNull();
        clock.advance(Duration.ofSeconds(30));
        assertThat(sessions.state(id)).isEqualTo(new SessionRevocation.State(cut, false));
        assertThat(sessions.sessionsNotBefore(id)).contains(cut);
    }

    @Test
    void logoutEvictsLocallyAndReadsPendingJpaChangesInTheSameTransaction() {
        UUID id = seed();
        assertThat(sessions.state(id).sessionsNotBefore()).isNull();
        clock.advance(Duration.ofSeconds(5));

        sessions.endAllSessions(id);

        assertThat(sessions.state(id)).isEqualTo(new SessionRevocation.State(clock.instant(), false));
        assertThat(sessions.sessionsNotBefore(id)).contains(clock.instant());
    }

    @Test
    void logoutCannotClearAPermanentRemovalMarker() {
        UUID id = seed();
        jdbc.update("delete from users where id = ?", id);
        sessions.endAllSessions(id);

        assertThat(sessions.state(id).permanentlyRemoved()).isTrue();
    }

    @Test
    void theRealDecoderAndTokenServiceRejectRemovedAccountsIncludingRenewal() {
        UUID id = seed();
        String token = mostlySpentToken(id);
        jdbc.update("delete from users where id = ?", id);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        assertThat(tokens.resolve(token)).isEmpty();
        assertThat(tokens.renew(token)).isEmpty();
    }

    @Test
    void aLiveAccountStillResolvesAndRenewsThroughTheRealDecoder() {
        String token = mostlySpentToken(seed());

        assertThat(tokens.resolve(token)).isPresent();
        String renewed = tokens.renew(token).orElseThrow();
        assertThat(tokens.resolve(renewed)).isPresent();
    }

    private UUID seed() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into users
                    (id, email, first_name, failed_logins, role, signup_source, state, version)
                values (?, ?, 'Session removal test', 0, 'CUSTOMER', 'EMAIL',
                        'PENDING_VERIFICATION', 0)
                """, id, id + "@example.invalid");
        return id;
    }

    private String mostlySpentToken(UUID id) {
        Instant now = Instant.now();
        return encoder.encode(JwtEncoderParameters.from(JwtClaimsSet.builder()
                .issuer("notjusttours")
                .issuedAt(now.minus(Duration.ofMinutes(50)))
                .expiresAt(now.plus(Duration.ofMinutes(10)))
                .claim("sst", now.minus(Duration.ofMinutes(50)).getEpochSecond())
                .subject(id.toString())
                .claim("email", id + "@example.invalid")
                .claim("name", "Session removal test")
                .claim("authorities", List.of("ROLE_CUSTOMER"))
                .build())).getTokenValue();
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-09-16T12:00:00Z");

        void advance(Duration duration) { now = now.plus(duration); }
        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
    }
}
