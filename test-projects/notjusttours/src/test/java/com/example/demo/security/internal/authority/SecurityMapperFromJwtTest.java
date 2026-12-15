package com.example.demo.security.internal.authority;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.security.UserRole;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Unit tests for {@link SecurityMapper#fromJwt} — the reverse of token issuance, used by the
 * {@code @Current*} argument resolver to rebuild the {@link UserRole} from the access token.
 */
class SecurityMapperFromJwtTest {

    private static Jwt.Builder jwt() {
        return Jwt.withTokenValue("token").header("alg", "RS256");
    }

    @Test
    void rebuildsAGuestFromAGuestToken() {
        UUID guestId = UUID.randomUUID();
        Jwt token = jwt().subject(guestId.toString())
                .claim("typ", "guest").claim("authorities", List.of("ROLE_GUEST")).build();

        UserRole role = SecurityMapper.fromJwt(token);

        assertThat(role).isInstanceOf(UserRole.GuestRole.class);
        assertThat(((UserRole.GuestRole) role).guestId()).isEqualTo(guestId);
    }

    /**
     * An admin's {@code PERM_*} authorities are its granted permission codes — read back exactly as they were
     * minted, so {@code /api/me} and a path rule see the same set. A plain {@code ROLE_ADMIN} token (an admin the
     * admin module knows nothing about) rebuilds with no permissions, and unknown authority strings are ignored.
     */
    @Test
    void rebuildsAnAdminWithItsPermissionsFromThePermAuthorities() {
        UUID id = UUID.randomUUID();
        Jwt token = jwt().subject(id.toString())
                .claim("email", "admin@example.com").claim("name", "Site Admin")
                .claim("authorities", List.of("ROLE_ADMIN", "PERM_MANAGE_ADMINS", "PERM_MANAGE_CREDITS", "SOMETHING_ELSE"))
                .build();

        UserRole role = SecurityMapper.fromJwt(token);

        assertThat(role).isInstanceOf(UserRole.AdminRole.class);
        UserRole.AdminRole admin = (UserRole.AdminRole) role;
        assertThat(admin.id()).isEqualTo(id);
        assertThat(admin.email()).isEqualTo("admin@example.com");
        assertThat(admin.permissions()).containsExactlyInAnyOrder("MANAGE_ADMINS", "MANAGE_CREDITS");
        assertThat(admin.hasPermission("MANAGE_ADMINS")).isTrue();
        assertThat(admin.hasPermission("MANAGE_PAYOUTS")).isFalse();

        UserRole plain = SecurityMapper.fromJwt(jwt().subject(id.toString())
                .claim("email", "admin@example.com").claim("name", "Site Admin")
                .claim("authorities", List.of("ROLE_ADMIN")).build());
        assertThat(((UserRole.AdminRole) plain).permissions()).isEmpty();
    }

    /** The mint side of the same mapping: ROLE_ADMIN first, then one PERM_ per code, sorted. */
    @Test
    void mintsAnAdminsPermissionsAsSortedPermAuthorities() {
        UserRole.AdminRole admin = new UserRole.AdminRole(UUID.randomUUID(), "Boss", "boss@example.com",
                java.util.Set.of("MANAGE_CREDITS", "MANAGE_ADMINS"));

        assertThat(SecurityMapper.authorities(admin)).extracting(a -> a.getAuthority())
                .containsExactly("ROLE_ADMIN", "PERM_MANAGE_ADMINS", "PERM_MANAGE_CREDITS");
        assertThat(SecurityMapper.authorities(new UserRole.AdminRole(UUID.randomUUID(), "Boss", "b@example.com")))
                .extracting(a -> a.getAuthority()).containsExactly("ROLE_ADMIN");
    }

    @Test
    void rebuildsASupplierWithTheSupplierIdClaim() {
        UUID id = UUID.randomUUID();
        UUID supplierId = UUID.randomUUID();
        Jwt token = jwt().subject(id.toString())
                .claim("email", "ops@supplier.com").claim("name", "Ops")
                .claim("authorities", List.of("ROLE_SUPPLIER"))
                .claim("supplierId", supplierId.toString())
                .build();

        UserRole role = SecurityMapper.fromJwt(token);

        assertThat(role).isInstanceOf(UserRole.SupplierRole.class);
        assertThat(((UserRole.SupplierRole) role).supplierId()).isEqualTo(supplierId);
    }

    @Test
    void rebuildsACustomer() {
        UUID id = UUID.randomUUID();
        Jwt token = jwt().subject(id.toString())
                .claim("email", "c@example.com").claim("name", "Cust")
                .claim("authorities", List.of("ROLE_CUSTOMER")).build();

        assertThat(SecurityMapper.fromJwt(token)).isInstanceOf(UserRole.CustomerRole.class);
    }

    @Test
    void aSupplierTokenWithoutASupplierIdIsRejectedNotAnNpe() {
        // A1: signature-valid but shaped differently — a hand-minted ops token, a second issuer sharing the key,
        // or a token in flight across a deploy that renamed the claim. This used to NPE out of the argument
        // resolver, turning every @Current* endpoint into a 500.
        Jwt token = jwt().subject(UUID.randomUUID().toString())
                .claim("authorities", List.of("ROLE_SUPPLIER")).build();

        assertThatThrownBy(() -> SecurityMapper.fromJwt(token))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("supplierId");
    }

    @Test
    void aTokenWithNoSubjectIsRejectedNotAnNpe() {
        Jwt token = jwt().claim("authorities", List.of("ROLE_CUSTOMER")).build();

        assertThatThrownBy(() -> SecurityMapper.fromJwt(token))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("sub");
    }

    @Test
    void aTokenWhoseSubjectIsNotAUuidIsRejected() {
        Jwt token = jwt().subject("service-account-7").claim("authorities", List.of("ROLE_CUSTOMER")).build();

        assertThatThrownBy(() -> SecurityMapper.fromJwt(token))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("not a UUID");
    }
}
