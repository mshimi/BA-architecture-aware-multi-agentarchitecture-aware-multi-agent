package com.example.demo.security.internal.token;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.security.UserRole;
import com.example.demo.security.internal.authority.AdminPermissionResolver;
import com.example.demo.security.internal.authority.SecurityMapper;
import com.example.demo.security.internal.config.AuthTokenProperties;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

/**
 * Default {@link TokenService}: mints a signed access token (JWT) from a delivery-neutral
 * {@link AuthenticatedUser}. Claims: {@code sub = userId}, {@code email}, {@code name}, the authorities
 * derived from the user's role + permissions via {@link SecurityMapper}, and (for suppliers) the
 * {@code supplierId} so a {@code SupplierRole} can be rebuilt from the token alone.
 *
 * <p>Also mints non-expiring <em>guest tokens</em> ({@code sub = guestId}, {@code authorities=[ROLE_GUEST]},
 * {@code typ = guest}, no {@code exp}) for anonymous visitors, and reads the guest id back out at
 * cart-merge time. A guest token carries no privileges beyond {@code ROLE_GUEST}, so its lifetime is
 * bounded by the cookie (and the signing key), not by the token itself.
 *
 * <p>A user token additionally carries {@code sst} — when the <em>session</em> started, as opposed to
 * {@code iat}, when this token was minted. {@link #renew(String)} copies a token's claims onto a fresh
 * {@code exp} but leaves {@code sst} alone, which is what bounds how long a session can be slid forward.
 */
@Service
class JwtTokenService implements TokenService {

    private static final String ISSUER = "notjusttours";
    private static final String GUEST_TYPE = "guest";

    /** When the session began (epoch seconds) — survives renewal, unlike {@code iat}. */
    static final String SESSION_START = "sst";

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final AuthTokenProperties tokens;
    private final java.time.Clock clock;
    private final AdminPermissionResolver permissions;

    JwtTokenService(JwtEncoder jwtEncoder, JwtDecoder jwtDecoder, AuthTokenProperties tokens, java.time.Clock clock,
            AdminPermissionResolver permissions) {
        this.clock = clock;
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.tokens = tokens;
        this.permissions = permissions;
    }

    @Override
    public String issue(AuthenticatedUser user) {
        return issue(user, permissions.permissionCodesOf(user));
    }

    @Override
    public String issue(AuthenticatedUser user, Set<String> adminPermissionCodes) {
        UserRole role = SecurityMapper.toUserRole(user, adminPermissionCodes);
        List<String> authorities = SecurityMapper.authorities(role).stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        Instant now = clock.instant();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plus(tokens.tokenTtl()))
                .claim(SESSION_START, now.getEpochSecond())
                .subject(user.userId().toString())
                .claim("email", user.email().value())
                .claim("name", user.displayName())
                .claim("authorities", authorities);
        if (user.role() == Role.SUPPLIER && user.supplierId() != null) {
            claims.claim("supplierId", user.supplierId().toString());
        }

        return jwtEncoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    }

    @Override
    public String issueGuest(UUID guestId) {
        // Deliberately no exp: a guest session must never expire server-side (it only carries ROLE_GUEST,
        // and losing it means losing the visitor's cart). iat still records when it was (re-)issued.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(clock.instant())
                .subject(guestId.toString())
                .claim("authorities", List.of("ROLE_GUEST"))
                .claim("typ", GUEST_TYPE)
                .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    @Override
    public Optional<UUID> readGuestId(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            if (!GUEST_TYPE.equals(jwt.getClaimAsString("typ"))) {
                return Optional.empty();
            }
            return Optional.of(UUID.fromString(jwt.getSubject()));
        } catch (JwtException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<UserRole> resolve(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(SecurityMapper.fromJwt(jwtDecoder.decode(token)));
        } catch (JwtException | IllegalArgumentException | NullPointerException invalid) {
            // NPE included defensively: fromJwt now rejects a missing claim with BadJwtException, but this is
            // the one caller on the token-blind /api/public/** path, where an unusable token must read as
            // "no visitor" rather than as a 500 on a public page.
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> renew(String token) {
        if (!tokens.renewalEnabled() || token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            return renew(jwtDecoder.decode(token));
        } catch (JwtException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    /**
     * A fresh token for the same session, or empty when this one must not be slid forward: a guest token (it
     * never expires, so there is nothing to renew), a token with no {@code exp}, one still more than half-valid,
     * or one whose session started longer ago than {@code app.auth.session-max}.
     *
     * <p>The claims are copied rather than rebuilt from {@code iam}, so renewal costs no query — the trade-off
     * being that a role or permission change only takes effect when the current token expires. That is bounded
     * by {@code session-max}, which is why the ceiling exists at all.
     */
    Optional<String> renew(Jwt jwt) {
        if (!tokens.renewalEnabled() || GUEST_TYPE.equals(jwt.getClaimAsString("typ"))) {
            return Optional.empty();
        }
        Instant expiresAt = jwt.getExpiresAt();
        if (expiresAt == null) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        if (now.isBefore(expiresAt.minus(tokens.tokenTtl().dividedBy(2)))) {
            return Optional.empty();   // still more than half-valid: nothing to do
        }
        Instant sessionStart = sessionStart(jwt);
        if (sessionStart == null || now.isAfter(sessionStart.plus(tokens.sessionMax()))) {
            return Optional.empty();   // the session has run its course — re-authentication required
        }

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plus(tokens.tokenTtl()))
                .claim(SESSION_START, sessionStart.getEpochSecond())
                .subject(jwt.getSubject())
                .claim("authorities", jwt.getClaimAsStringList("authorities"));
        copyIfPresent(jwt, claims, "email");
        copyIfPresent(jwt, claims, "name");
        copyIfPresent(jwt, claims, "supplierId");

        return Optional.of(jwtEncoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue());
    }

    /**
     * When the session began. Falls back to {@code iat} for tokens minted before {@code sst} existed, so a
     * session in flight across the deploy that added it is renewable rather than abruptly ended.
     */
    private static Instant sessionStart(Jwt jwt) {
        Object claim = jwt.getClaim(SESSION_START);
        if (claim instanceof Number seconds) {
            return Instant.ofEpochSecond(seconds.longValue());
        }
        if (claim instanceof Instant instant) {
            return instant;
        }
        return jwt.getIssuedAt();
    }

    private static void copyIfPresent(Jwt jwt, JwtClaimsSet.Builder claims, String name) {
        String value = jwt.getClaimAsString(name);
        if (value != null) {
            claims.claim(name, value);
        }
    }
}
