package com.example.demo.security;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The current principal as the application sees it — the canonical "user details" used across the
 * filter chains and the views. It is the security-context principal for the stateful web chain.
 *
 * <p>Sealed so authorization checks (and the UI) can exhaustively {@code switch} / {@code instanceof}.
 * A signed-in user is an {@link AuthenticatedRole}, which carries the shared identity (id, display name,
 * email); the supplier role adds its supplier link. {@link GuestRole} is an unauthenticated visitor — no
 * identity beyond the stable guest id.
 *
 * <p>Authorization is role-based ({@code ROLE_*} authorities + the path rules in the security config), and for
 * administrators additionally permission-based: an {@link AdminRole} carries the permission codes the
 * {@code admin} module granted it, minted into the token as {@code PERM_<code>} authorities so a path rule can
 * demand one ({@code hasAuthority("PERM_MANAGE_ADMINS")}). A first version of that model was deleted 2026-08-03
 * because nothing granted or checked it; this one exists because the {@code admin} module now does both.
 */
public sealed interface UserRole permits UserRole.AuthenticatedRole, UserRole.GuestRole {

    /**
     * A signed-in user. Carries the identity shared by every authenticated role — the base "user
     * details" the app reads (e.g. the sidebar's user strip) regardless of the concrete role.
     */
    sealed interface AuthenticatedRole extends UserRole permits AdminRole, SupplierRole, CustomerRole {

        UUID id();

        String displayName();

        String email();

        /** Human-readable role name for display, e.g. {@code "Admin"}. */
        default String roleLabel() {
            return switch (this) {
                case AdminRole ignored -> "Admin";
                case SupplierRole ignored -> "Supplier";
                case CustomerRole ignored -> "Customer";
            };
        }
    }

    /**
     * Internal staff, with the permission codes granted to them by the {@code admin} module — the strings the
     * token carries as {@code PERM_<code>} authorities. Empty for an admin the module knows nothing about (a
     * legacy token, a standalone security test), which reads as role-only: {@code /api/admin/**} opens, the
     * permission-gated paths do not.
     */
    record AdminRole(UUID id, String displayName, String email, Set<String> permissions) implements AuthenticatedRole {
        public AdminRole {
            Objects.requireNonNull(id, "id");
            permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
        }

        /** An admin with no granted permissions — role-only. */
        public AdminRole(UUID id, String displayName, String email) {
            this(id, displayName, email, Set.of());
        }

        /** Whether this admin holds the given permission code (e.g. {@code "MANAGE_ADMINS"}). */
        public boolean hasPermission(String code) {
            return permissions.contains(code);
        }
    }

    /**
     * Supplier staff, linked to their {@code supplierId}. The {@code supplierId} scopes what they may act
     * on (a supplier user operates only within their own supplier), so it is always present.
     */
    record SupplierRole(UUID id, String displayName, String email, UUID supplierId)
            implements AuthenticatedRole {
        public SupplierRole {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(supplierId, "supplierId");
        }
    }

    /** A regular customer. */
    record CustomerRole(UUID id, String displayName, String email) implements AuthenticatedRole {
        public CustomerRole {
            Objects.requireNonNull(id, "id");
        }
    }

    /**
     * An unauthenticated visitor. Carries a {@code guestId} — a stable identity minted on first visit and
     * carried in a stateless guest JWT (an {@code HttpOnly} {@code access_token} cookie, {@code typ=guest});
     * the API is stateless, so there is no session. It lets a guest's actions be attributed and their cart
     * persisted, then merged into the account they sign in / sign up with.
     */
    record GuestRole(UUID guestId) implements UserRole {
        public GuestRole {
            Objects.requireNonNull(guestId, "guestId");
        }
    }
}
