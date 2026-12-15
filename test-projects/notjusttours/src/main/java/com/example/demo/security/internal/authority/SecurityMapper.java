package com.example.demo.security.internal.authority;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.AdminPermissionSource;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Maps an iam {@link AuthenticatedUser} into the security model: its {@link UserRole} and the Spring
 * Security {@link GrantedAuthority}s derived from the role — and, for an administrator, from the permission
 * codes the {@code admin} module granted. Used by both the web session and the API token edges. Internal to
 * the security module.
 *
 * <p>Authorities are the single {@code ROLE_<role>} plus, for an admin, one {@code PERM_<code>} per granted
 * permission ({@link AdminPermissionSource#authority}). {@link #fromJwt} reverses exactly that: the role from
 * {@code ROLE_*}, an admin's codes from {@code PERM_*}, and any other authority string is ignored — so a token
 * minted by an older or newer version still resolves to the role it names.
 */
public final class SecurityMapper {

    private SecurityMapper() {
    }

    /** {@code AuthenticatedUser} → {@link UserRole}, carrying identity; an admin with no permissions. */
    public static UserRole toUserRole(AuthenticatedUser user) {
        return toUserRole(user, Set.of());
    }

    /**
     * {@code AuthenticatedUser} → {@link UserRole}, carrying identity and — for an admin — the permission codes
     * to mint. The codes are ignored for any other role: only an {@link UserRole.AdminRole} carries them.
     */
    public static UserRole toUserRole(AuthenticatedUser user, Set<String> adminPermissionCodes) {
        UUID id = user.userId();
        String name = user.displayName();
        String email = user.email().value();
        return switch (user.role()) {
            case ADMIN -> new UserRole.AdminRole(id, name, email, adminPermissionCodes);
            case SUPPLIER -> new UserRole.SupplierRole(id, name, email, user.supplierId());
            case CUSTOMER -> new UserRole.CustomerRole(id, name, email);
        };
    }

    /**
     * {@link UserRole} → authorities: the single {@code ROLE_<role>}, plus for an admin one {@code PERM_<code>}
     * per granted permission (sorted, so two tokens for the same grants read the same).
     */
    public static Set<GrantedAuthority> authorities(UserRole role) {
        return switch (role) {
            case UserRole.AdminRole admin -> {
                Set<GrantedAuthority> all = new LinkedHashSet<>();
                all.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
                admin.permissions().stream().sorted()
                        .forEach(code -> all.add(new SimpleGrantedAuthority(AdminPermissionSource.authority(code))));
                yield Collections.unmodifiableSet(all);
            }
            case UserRole.SupplierRole ignored -> Set.of(new SimpleGrantedAuthority("ROLE_SUPPLIER"));
            case UserRole.CustomerRole ignored -> Set.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
            case UserRole.GuestRole ignored -> Set.of(new SimpleGrantedAuthority("ROLE_GUEST"));
        };
    }

    /**
     * Rebuild a {@link UserRole} from a decoded access token — the reverse of {@link #toUserRole} /
     * {@link #authorities}, so issuance and resolution share one mapping. A {@code typ=guest} (or
     * {@code ROLE_GUEST}) token becomes a {@link UserRole.GuestRole}; otherwise the role is taken from the
     * {@code ROLE_*} authority, identity from {@code sub}/{@code name}/{@code email}, an admin's permission
     * codes from the {@code PERM_*} authorities, and a supplier's {@code supplierId} from its claim. Any other
     * authority string is ignored.
     */
    public static UserRole fromJwt(Jwt jwt) {
        List<String> claimed = jwt.getClaimAsStringList("authorities");
        Set<String> authorities = claimed == null ? Set.of() : Set.copyOf(claimed);
        UUID id = requireUuid(jwt.getSubject(), "sub");

        if ("guest".equals(jwt.getClaimAsString("typ")) || authorities.contains("ROLE_GUEST")) {
            return new UserRole.GuestRole(id);
        }

        String name = jwt.getClaimAsString("name");
        String email = jwt.getClaimAsString("email");
        if (authorities.contains("ROLE_ADMIN")) {
            Set<String> permissions = authorities.stream()
                    .filter(a -> a.startsWith(AdminPermissionSource.AUTHORITY_PREFIX))
                    .map(a -> a.substring(AdminPermissionSource.AUTHORITY_PREFIX.length()))
                    .collect(Collectors.toUnmodifiableSet());
            return new UserRole.AdminRole(id, name, email, permissions);
        }
        if (authorities.contains("ROLE_SUPPLIER")) {
            UUID supplierId = requireUuid(jwt.getClaimAsString("supplierId"), "supplierId");
            return new UserRole.SupplierRole(id, name, email, supplierId);
        }
        return new UserRole.CustomerRole(id, name, email);
    }

    /**
     * A required UUID claim, or {@link BadJwtException} — never an NPE from {@code UUID.fromString(null)}.
     *
     * <p>{@code fromJwt} used to assume every signature-valid token had exactly the claim shape this version
     * mints, so a {@code ROLE_SUPPLIER} token with no {@code supplierId}, or any token whose {@code sub} is not a
     * UUID, threw out of the argument resolver and turned every {@code @Current*} endpoint into a 500 (A1). The
     * realistic triggers are ordinary: hand-minted ops tokens, a second issuer sharing the key, or tokens still in
     * flight across a deploy that renames a claim. A {@code BadJwtException} is a {@code JwtException}, so
     * {@code TokenService.resolve} already reads it as "no visitor" on the token-blind public paths.
     */
    private static UUID requireUuid(String value, String claim) {
        if (value == null || value.isBlank()) {
            throw new BadJwtException("token is missing the required '" + claim + "' claim");
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException notAUuid) {
            throw new BadJwtException("token claim '" + claim + "' is not a UUID", notAUuid);
        }
    }
}
