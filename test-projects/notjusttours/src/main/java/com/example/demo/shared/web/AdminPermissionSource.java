package com.example.demo.shared.web;

import java.util.Set;
import java.util.UUID;

/**
 * Where the security layer asks what an administrator is allowed to do — the codes it mints into an admin's
 * token as {@code PERM_<code>} authorities beside {@code ROLE_ADMIN}, and reports on {@code /api/me}.
 *
 * <p>Implemented by the {@code admin} module (the owner of admins and their grants), consumed by
 * {@code security}. It lives in {@code shared} for the same reason {@link SupplierAccessGate} does: {@code admin}
 * itself reads {@code security} (its controllers resolve the calling admin through {@code @CurrentAdmin}), so
 * {@code security} must not import {@code admin} back — a port here is the one place both may point at without
 * a cycle. Codes travel as strings so {@code security} never learns the admin module's enum.
 *
 * <p>Absent (no bean, e.g. a standalone {@code security} test) the resolver treats every admin as having no
 * permissions, which is exactly the role-only behaviour the platform had before permissions were granted.
 */
public interface AdminPermissionSource {

    /** The authority prefix a permission code is minted under, e.g. {@code PERM_MANAGE_ADMINS}. */
    String AUTHORITY_PREFIX = "PERM_";

    /** The Spring Security authority for a permission code. */
    static String authority(String code) {
        return AUTHORITY_PREFIX + code;
    }

    /** The codes currently granted to this admin — empty for an unknown or revoked admin. */
    Set<String> permissionCodesOf(UUID adminUserId);

    /** Every code that exists — what a full-power principal (the dev-profile admin) is minted with. */
    Set<String> allPermissionCodes();
}
