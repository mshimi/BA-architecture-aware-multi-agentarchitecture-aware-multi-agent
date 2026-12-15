package com.example.demo.security.internal.web;

import com.example.demo.customer.CustomerQueries;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.security.UserRole;
import com.example.demo.security.internal.authority.AdminPermissionResolver;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Assembles a {@link SessionResponse} from the modules that own each part: identity + role from
 * {@code iam}/{@code security}, and locale {@link SessionResponse.Preferences} from the {@code customer}
 * read API ({@link CustomerQueries}). Shared by the auth endpoints (which build it from the
 * just-authenticated user) and {@code /api/me} (which rebuilds it from the current {@link UserRole}).
 *
 * <p>The response's {@code permissions} list carries an administrator's granted permission codes (from the
 * {@code admin} module — at sign-in resolved fresh, on {@code /api/me} read back from the token, so the two
 * agree); it is empty for every other role and for an admin the module knows nothing about.
 */
@Component
class SessionResponseAssembler {

    private final CustomerQueries customerQueries;
    private final AdminPermissionResolver permissions;

    SessionResponseAssembler(CustomerQueries customerQueries, AdminPermissionResolver permissions) {
        this.customerQueries = customerQueries;
        this.permissions = permissions;
    }

    /** Build from a freshly-authenticated user (login / signup / OAuth). */
    SessionResponse fromAuthenticatedUser(AuthenticatedUser user) {
        return new SessionResponse(
                user.role().name(),
                new SessionResponse.UserInfo(user.userId().toString(), user.displayName(), user.email().value()),
                codes(permissions.permissionCodesOf(user)),
                preferences(user.userId()),
                null,
                user.newlyRegistered());
    }

    /**
     * Build for an account that registered but still has to confirm its email. Deliberately carries no
     * preferences: nothing was granted, because no session was established — the body exists only so the
     * client can show "we sent you a link" and prefill the address.
     */
    SessionResponse pendingVerification(AuthenticatedUser user) {
        return new SessionResponse(
                user.role().name(),
                new SessionResponse.UserInfo(user.userId().toString(), user.displayName(), user.email().value()),
                List.of(),
                null,
                null,
                user.newlyRegistered(),
                true);
    }

    /** Build from the current principal (used by {@code /api/me}). */
    SessionResponse fromUserRole(UserRole role) {
        return switch (role) {
            case UserRole.GuestRole guest ->
                    new SessionResponse("GUEST", null, List.of(), null, guest.guestId().toString(), false);
            case UserRole.AdminRole admin ->
                    authenticated("ADMIN", admin.id(), admin.displayName(), admin.email(), admin.permissions());
            case UserRole.SupplierRole supplier ->
                    authenticated("SUPPLIER", supplier.id(), supplier.displayName(), supplier.email(), Set.of());
            case UserRole.CustomerRole customer ->
                    authenticated("CUSTOMER", customer.id(), customer.displayName(), customer.email(), Set.of());
        };
    }

    private SessionResponse authenticated(String role, UUID id, String displayName, String email,
            Set<String> permissionCodes) {
        return new SessionResponse(
                role,
                new SessionResponse.UserInfo(id.toString(), displayName, email),
                codes(permissionCodes),
                preferences(id),
                null,
                false);
    }

    /** Sorted, so the same grants always read the same on the wire. */
    private static List<String> codes(Set<String> permissionCodes) {
        return permissionCodes.stream().sorted().toList();
    }

    private SessionResponse.Preferences preferences(UUID userId) {
        return customerQueries.localePreferences(userId)
                .map(p -> new SessionResponse.Preferences(
                        p.preferredLanguage() == null ? null : p.preferredLanguage().code(),
                        p.preferredCurrency() == null ? null : p.preferredCurrency().code()))
                .orElse(null);
    }
}
