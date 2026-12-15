package com.example.demo.security.internal.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.SessionRevocation;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The revocation cut, enforced at the decoder: a session started before the account's cut is dead —
 * including a renewed token, because renewal copies {@code sst} — while guests, unknown subjects and
 * uncut accounts pass untouched.
 */
class SessionRevocationValidatorTest {

    private static final Instant CUT = Instant.parse("2026-08-10T12:00:00Z");
    private static final UUID CUT_USER = UUID.randomUUID();
    private static final UUID REMOVED_USER = UUID.randomUUID();

    private final SessionRevocation oneCut = new SessionRevocation() {
        @Override
        public void endAllSessions(UUID userId) {
        }

        @Override
        public Optional<Instant> sessionsNotBefore(UUID userId) {
            return CUT_USER.equals(userId) ? Optional.of(CUT) : Optional.empty();
        }

        @Override
        public State state(UUID userId) {
            return REMOVED_USER.equals(userId)
                    ? new State(null, true) : SessionRevocation.super.state(userId);
        }
    };

    private final SessionRevocationValidator validator = new SessionRevocationValidator(oneCut);

    private static Jwt token(UUID subject, Instant sessionStart, Map<String, Object> extraClaims) {
        Map<String, Object> claims = new HashMap<>(extraClaims);
        claims.put("sub", subject.toString());
        if (sessionStart != null) {
            claims.put("sst", sessionStart.getEpochSecond());
        }
        return new Jwt("token-value", sessionStart, Instant.parse("2027-01-01T00:00:00Z"),
                Map.of("alg", "RS256"), claims);
    }

    @Test
    void aSessionStartedBeforeTheCutIsDead() {
        Jwt stale = token(CUT_USER, CUT.minusSeconds(60), Map.of());
        assertThat(validator.validate(stale).hasErrors()).isTrue();
    }

    @Test
    void aSessionStartedAfterTheCutLives() {
        Jwt fresh = token(CUT_USER, CUT.plusSeconds(60), Map.of());
        assertThat(validator.validate(fresh).hasErrors()).isFalse();
    }

    @Test
    void anAccountWithNoCutPassesUntouched() {
        Jwt any = token(UUID.randomUUID(), CUT.minusSeconds(3600), Map.of());
        assertThat(validator.validate(any).hasErrors()).isFalse();
    }

    @Test
    void aGuestTokenNeverPaysTheLookup() {
        Jwt guest = token(CUT_USER, CUT.minusSeconds(3600), Map.of("typ", "guest"));
        var noLookups = new SessionRevocationValidator(new SessionRevocation() {
            @Override public void endAllSessions(UUID userId) {
                throw new AssertionError("Guest must not end account sessions");
            }
            @Override public Optional<Instant> sessionsNotBefore(UUID userId) {
                throw new AssertionError("Guest must not look up account state");
            }
        });
        assertThat(noLookups.validate(guest).hasErrors()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(longs = {-600, 0, 600})
    void permanentRemovalRejectsEverySessionStart(long secondsFromCut) {
        assertThat(validator.validate(token(REMOVED_USER, CUT.plusSeconds(secondsFromCut), Map.of()))
                .hasErrors()).isTrue();
    }

    @Test
    void permanentRemovalRejectsATokenWithoutSessionTimestamps() {
        assertThat(validator.validate(token(REMOVED_USER, null, Map.of())).hasErrors()).isTrue();
    }

    @Test
    void aRenewedTokenCannotOutrunPermanentRemoval() {
        Jwt renewed = new Jwt("token-value", CUT.plusSeconds(300),
                Instant.parse("2027-01-01T00:00:00Z"), Map.of("alg", "RS256"),
                Map.of("sub", REMOVED_USER.toString(), "sst", CUT.minusSeconds(600).getEpochSecond()));
        assertThat(validator.validate(renewed).hasErrors()).isTrue();
    }

    @Test
    void aRenewedTokenCannotOutrunTheCutBecauseSstSurvivesRenewal() {
        // Renewal mints a fresh iat but copies sst — this token was "renewed" after the cut, yet its
        // session began before it, so it dies exactly like the original would have.
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", CUT_USER.toString());
        claims.put("sst", CUT.minusSeconds(600).getEpochSecond());
        Jwt renewed = new Jwt("token-value", CUT.plusSeconds(300) /* fresh iat */,
                Instant.parse("2027-01-01T00:00:00Z"), Map.of("alg", "RS256"), claims);
        assertThat(validator.validate(renewed).hasErrors()).isTrue();
    }
}
