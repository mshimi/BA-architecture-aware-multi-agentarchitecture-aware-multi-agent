package com.example.demo.security.internal.token;

import com.example.demo.iam.SessionRevocation;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Rejects a signature-valid token whose SESSION was ended — the enforcement half of
 * {@link SessionRevocation}, run inside the {@code JwtDecoder} so every consumer of the decoder
 * (the resource-server filter, {@code TokenService.resolve}, renewal) applies it identically.
 *
 * <p>Compares the account's revocation cut against {@code sst} (when the session STARTED), not
 * {@code iat}: renewal mints fresh {@code iat}s but copies {@code sst}, so a renewed token can never
 * outrun a cut. Guest tokens skip the check — they carry only {@code ROLE_GUEST} and no account to
 * revoke against, and charging every anonymous page view a lookup would buy nothing.
 *
 * <p>Permanently removed accounts are rejected regardless of token timestamps, using IAM's retained
 * removal marker. An unknown subject still validates: the dev profile's injected principal has no
 * account row. A removed account remains distinguishable from such an unknown ID after deletion.
 */
public final class SessionRevocationValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error SESSION_ENDED =
            new OAuth2Error("invalid_token", "The session has been ended", null);

    private final SessionRevocation revocation;

    public SessionRevocationValidator(SessionRevocation revocation) {
        this.revocation = revocation;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        if ("guest".equals(token.getClaimAsString("typ"))) {
            return OAuth2TokenValidatorResult.success();
        }
        UUID userId = subjectOf(token);
        if (userId == null) {
            return OAuth2TokenValidatorResult.success(); // not ours to judge — the claim shape guard handles it
        }
        SessionRevocation.State state = revocation.state(userId);
        if (state.permanentlyRemoved()) {
            return OAuth2TokenValidatorResult.failure(SESSION_ENDED);
        }
        Instant cut = state.sessionsNotBefore();
        if (cut == null) {
            return OAuth2TokenValidatorResult.success();
        }
        Instant sessionStart = sessionStart(token);
        if (sessionStart == null || sessionStart.isBefore(cut)) {
            return OAuth2TokenValidatorResult.failure(SESSION_ENDED);
        }
        return OAuth2TokenValidatorResult.success();
    }

    private static UUID subjectOf(Jwt token) {
        try {
            return token.getSubject() == null ? null : UUID.fromString(token.getSubject());
        } catch (IllegalArgumentException notAUuid) {
            return null;
        }
    }

    /** When the session began — {@code sst}, falling back to {@code iat} for tokens minted before it existed. */
    private static Instant sessionStart(Jwt token) {
        Object claim = token.getClaim(JwtTokenService.SESSION_START);
        if (claim instanceof Number seconds) {
            return Instant.ofEpochSecond(seconds.longValue());
        }
        if (claim instanceof Instant instant) {
            return instant;
        }
        return token.getIssuedAt();
    }
}
