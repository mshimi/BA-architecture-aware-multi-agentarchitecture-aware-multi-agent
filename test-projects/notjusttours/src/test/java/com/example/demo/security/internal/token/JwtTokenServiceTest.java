package com.example.demo.security.internal.token;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.security.UserRole;
import com.example.demo.security.internal.config.AuthTokenProperties;
import com.example.demo.security.internal.config.JwtConfig;
import com.example.demo.shared.inputs.Email;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.Set;
import java.util.UUID;
import com.example.demo.security.internal.authority.AdminPermissionResolver;
import org.springframework.beans.factory.ObjectProvider;
import org.junit.jupiter.api.Test;
import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * Verifies the {@link TokenService} implementation ({@link JwtTokenService}) mints a valid, decodable
 * JWT carrying the user's identity and the authorities derived from the role.
 */
class JwtTokenServiceTest {

    /** No cut anywhere — revocation has its own test; here every session reads as alive. */
    private static final com.example.demo.iam.SessionRevocation NO_CUTS = new com.example.demo.iam.SessionRevocation() {
        @Override
        public void endAllSessions(UUID userId) {
        }

        @Override
        public java.util.Optional<java.time.Instant> sessionsNotBefore(UUID userId) {
            return java.util.Optional.empty();
        }
    };

    /**
     * The admin-permission source as seen by a security module running WITHOUT the admin module: nothing to
     * resolve, so an admin is minted role-only unless the caller hands the codes over explicitly.
     */
    private static final AdminPermissionResolver NO_GRANTS = new AdminPermissionResolver(new StaticObjectProvider<>(null));

    private final JwtConfig jwtConfig = new JwtConfig();
    private final KeyPair keyPair = JwtConfig.generatedKeyPair();
    private final JwtDecoder decoder = jwtConfig.jwtDecoder(keyPair, NO_CUTS);
    private final AuthTokenProperties properties =
            new AuthTokenProperties(Duration.ofHours(1), Duration.ofHours(12), Duration.ofDays(400), true);
    private final TokenService tokenService = new JwtTokenService(jwtConfig.jwtEncoder(keyPair), decoder, properties,
            java.time.Clock.systemUTC(), NO_GRANTS);

    @Test
    void issuesADecodableJwtWithIdentityAndAuthorities() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser user = new AuthenticatedUser(
                userId,
                new Email("admin@example.com"),
                "Site Admin",
                Role.ADMIN,
                null,
                false);

        String token = tokenService.issue(user);

        Jwt jwt = decoder.decode(token); // also verifies the signature
        assertThat(jwt.getSubject()).isEqualTo(userId.toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("admin@example.com");
        assertThat(jwt.getClaimAsString("name")).isEqualTo("Site Admin");
        assertThat(jwt.<java.util.List<String>>getClaim("authorities")).containsExactly("ROLE_ADMIN");
        assertThat(jwt.getExpiresAt()).isNotNull();
    }

    @Test
    void carriesTheSupplierIdClaimForSuppliers() {
        UUID supplierId = UUID.randomUUID();
        AuthenticatedUser supplier = new AuthenticatedUser(
                UUID.randomUUID(), new Email("ops@supplier.com"), "Supplier Ops",
                Role.SUPPLIER, supplierId, false);

        Jwt jwt = decoder.decode(tokenService.issue(supplier));

        assertThat(jwt.<java.util.List<String>>getClaim("authorities")).contains("ROLE_SUPPLIER");
        assertThat(jwt.getClaimAsString("supplierId")).isEqualTo(supplierId.toString());
    }

    @Test
    void issuesAGuestTokenAndReadsTheGuestIdBack() {
        UUID guestId = UUID.randomUUID();

        String token = tokenService.issueGuest(guestId);

        Jwt jwt = decoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo(guestId.toString());
        assertThat(jwt.getClaimAsString("typ")).isEqualTo("guest");
        assertThat(jwt.<java.util.List<String>>getClaim("authorities")).containsExactly("ROLE_GUEST");
        // Guest sessions must never expire server-side — the token carries no exp claim.
        assertThat(jwt.getExpiresAt()).isNull();
        assertThat(tokenService.readGuestId(token)).contains(guestId);
    }

    @Test
    void readGuestIdRejectsANonGuestToken() {
        AuthenticatedUser user = new AuthenticatedUser(
                UUID.randomUUID(), new Email("c@example.com"), "Cust", Role.CUSTOMER, null, false);

        // A customer token has no typ=guest claim → must not be accepted as a guest id.
        assertThat(tokenService.readGuestId(tokenService.issue(user))).isEmpty();
        assertThat(tokenService.readGuestId("not-a-jwt")).isEmpty();
        assertThat(tokenService.readGuestId(null)).isEmpty();
    }

    @Test
    void resolvesATokenToItsVisitorRole() {
        UUID customerId = UUID.randomUUID();
        AuthenticatedUser customer = new AuthenticatedUser(
                customerId, new Email("c@example.com"), "Cara", Role.CUSTOMER, null, false);

        assertThat(tokenService.resolve(tokenService.issue(customer)))
                .get().isInstanceOfSatisfying(UserRole.CustomerRole.class,
                        role -> assertThat(role.id()).isEqualTo(customerId));

        UUID guestId = UUID.randomUUID();
        assertThat(tokenService.resolve(tokenService.issueGuest(guestId)))
                .get().isInstanceOfSatisfying(UserRole.GuestRole.class,
                        role -> assertThat(role.guestId()).isEqualTo(guestId));

        assertThat(tokenService.resolve("not-a-jwt")).isEmpty();
        assertThat(tokenService.resolve(null)).isEmpty();
    }

    // --- Sliding renewal (CC-5) ---------------------------------------------------------------------------

    /**
     * An admin's permissions ride the token as {@code PERM_<code>} authorities beside {@code ROLE_ADMIN} — the shape
     * a path rule's {@code hasAuthority("PERM_MANAGE_ADMINS")} reads. Resolved from the admin module at mint time
     * when there is one; here handed over explicitly, the way the dev injection and this test do.
     */
    @Test
    void mintsAnAdminsPermissionsAsPermAuthorities() {
        AuthenticatedUser admin = new AuthenticatedUser(
                UUID.randomUUID(), new Email("boss@example.com"), "Boss", Role.ADMIN, null, false);

        Jwt jwt = decoder.decode(tokenService.issue(admin, Set.of("MANAGE_ADMINS", "MANAGE_CREDITS")));

        assertThat(jwt.<java.util.List<String>>getClaim("authorities"))
                .containsExactly("ROLE_ADMIN", "PERM_MANAGE_ADMINS", "PERM_MANAGE_CREDITS"); // sorted, role first
        // and the same codes are ignored for anyone who is not an admin
        AuthenticatedUser customer = new AuthenticatedUser(
                UUID.randomUUID(), new Email("c@example.com"), "Cara", Role.CUSTOMER, null, false);
        assertThat(decoder.decode(tokenService.issue(customer, Set.of("MANAGE_ADMINS")))
                .<java.util.List<String>>getClaim("authorities")).containsExactly("ROLE_CUSTOMER");
    }

    /** With no admin module to ask, {@link TokenService#issue(AuthenticatedUser)} mints an admin role-only. */
    @Test
    void withoutAPermissionSourceAnAdminIsRoleOnly() {
        AuthenticatedUser admin = new AuthenticatedUser(
                UUID.randomUUID(), new Email("boss@example.com"), "Boss", Role.ADMIN, null, false);

        assertThat(decoder.decode(tokenService.issue(admin)).<java.util.List<String>>getClaim("authorities"))
                .containsExactly("ROLE_ADMIN");
    }

    /**
     * Renewal copies the authorities claim whole, so a permission grant survives it — and a REVOKED grant does not
     * die with it either: that is what ending the sessions after a change is for.
     */
    @Test
    void renewalKeepsThePermAuthorities() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("notjusttours")
                .issuedAt(now.minus(Duration.ofMinutes(50)))
                .expiresAt(now.plus(Duration.ofMinutes(10)))
                .claim(JwtTokenService.SESSION_START, now.minus(Duration.ofMinutes(50)).getEpochSecond())
                .subject(UUID.randomUUID().toString())
                .claim("email", "boss@example.com")
                .claim("name", "Boss")
                .claim("authorities", List.of("ROLE_ADMIN", "PERM_MANAGE_ADMINS"))
                .build();
        String mostlySpent = jwtConfig.jwtEncoder(keyPair).encode(JwtEncoderParameters.from(claims)).getTokenValue();

        String renewed = tokenService.renew(mostlySpent).orElseThrow();

        assertThat(decoder.decode(renewed).<java.util.List<String>>getClaim("authorities"))
                .containsExactly("ROLE_ADMIN", "PERM_MANAGE_ADMINS");
    }

    /**
     * A token with {@code remaining} left of its hour and a session that started {@code sessionAge} ago. Built by
     * hand rather than by sleeping, so the boundaries are exact.
     */
    private String tokenWith(Duration remaining, Duration sessionAge) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("notjusttours")
                .issuedAt(now.minus(Duration.ofHours(1)).plus(remaining))
                .expiresAt(now.plus(remaining))
                .claim(JwtTokenService.SESSION_START, now.minus(sessionAge).getEpochSecond())
                .subject(UUID.randomUUID().toString())
                .claim("email", "cara@example.com")
                .claim("name", "Cara")
                .claim("authorities", List.of("ROLE_CUSTOMER"))
                .build();
        return jwtConfig.jwtEncoder(keyPair).encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    @Test
    void aFreshTokenIsNotRenewed() {
        AuthenticatedUser customer = new AuthenticatedUser(
                UUID.randomUUID(), new Email("c@example.com"), "Cara", Role.CUSTOMER, null, false);

        // More than half its life left: nothing to do, and no pointless Set-Cookie on every request.
        assertThat(tokenService.renew(tokenService.issue(customer))).isEmpty();
    }

    @Test
    void aMostlySpentTokenIsRenewedKeepingTheIdentityAndTheSessionStart() {
        String old = tokenWith(Duration.ofMinutes(10), Duration.ofHours(2));
        Jwt before = decoder.decode(old);

        String renewed = tokenService.renew(old).orElseThrow();

        Jwt after = decoder.decode(renewed);
        assertThat(after.getSubject()).isEqualTo(before.getSubject());
        assertThat(after.getClaimAsString("email")).isEqualTo("cara@example.com");
        assertThat(after.<List<String>>getClaim("authorities")).containsExactly("ROLE_CUSTOMER");
        assertThat(after.getExpiresAt()).isAfter(before.getExpiresAt());
        // sst survives renewal — it is what bounds how long the session can be slid forward.
        assertThat(after.getClaim(JwtTokenService.SESSION_START).toString())
                .isEqualTo(before.getClaim(JwtTokenService.SESSION_START).toString());
    }

    @Test
    void aSessionPastItsCeilingIsNotRenewed() {
        // 13h > app.auth.session-max: the user re-authenticates instead of sliding on forever.
        assertThat(tokenService.renew(tokenWith(Duration.ofMinutes(10), Duration.ofHours(13)))).isEmpty();
    }

    @Test
    void aGuestTokenIsNeverRenewed() {
        // It has no exp to extend; the cookie is what bounds a guest session.
        assertThat(tokenService.renew(tokenService.issueGuest(UUID.randomUUID()))).isEmpty();
    }

    @Test
    void renewalCanBeSwitchedOffEntirely() {
        TokenService noRenewal = new JwtTokenService(jwtConfig.jwtEncoder(keyPair), decoder,
                new AuthTokenProperties(Duration.ofHours(1), Duration.ZERO, Duration.ofDays(400), true),
                java.time.Clock.systemUTC(), NO_GRANTS);

        assertThat(noRenewal.renew(tokenWith(Duration.ofMinutes(10), Duration.ofHours(2)))).isEmpty();
    }

    @Test
    void aTokenMintedBeforeSessionStartExistedFallsBackToItsIssueTime() {
        Instant now = Instant.now();
        JwtClaimsSet legacy = JwtClaimsSet.builder()
                .issuer("notjusttours")
                .issuedAt(now.minus(Duration.ofMinutes(50)))   // no sst claim: minted by the previous version
                .expiresAt(now.plus(Duration.ofMinutes(10)))
                .subject(UUID.randomUUID().toString())
                .claim("authorities", List.of("ROLE_CUSTOMER"))
                .build();
        String old = jwtConfig.jwtEncoder(keyPair).encode(JwtEncoderParameters.from(legacy)).getTokenValue();

        // A session in flight across the deploy that added sst stays renewable rather than ending abruptly.
        assertThat(tokenService.renew(old)).isPresent();
    }

    @Test
    void renewRejectsGarbage() {
        assertThat(tokenService.renew("not-a-jwt")).isEmpty();
        assertThat(tokenService.renew(null)).isEmpty();
    }

    /** An {@link ObjectProvider} over one fixed instance (or none) — enough for a unit test. */
    private static final class StaticObjectProvider<T> implements ObjectProvider<T> {
        private final T instance;

        StaticObjectProvider(T instance) {
            this.instance = instance;
        }

        @Override
        public T getObject(Object... args) {
            return instance;
        }

        @Override
        public T getObject() {
            return instance;
        }

        @Override
        public T getIfAvailable() {
            return instance;
        }

        @Override
        public T getIfUnique() {
            return instance;
        }
    }
}
