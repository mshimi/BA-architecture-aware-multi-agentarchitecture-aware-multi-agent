package com.example.demo.admin.internal.web.views;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The console's view of administrators — a namespace for the two shapes the endpoints return and the records they
 * share. Permissions travel as {@code {code, label, description}} (plus {@code granted} on the detail's full
 * catalogue), so the console renders the backend's wording and never branches on a code.
 */
public interface AdminView {

    /** One row of the list. */
    record AdminSummary(
            UUID id,
            String email,
            String displayName,
            String status,
            List<PermissionView> permissions,
            Instant createdAt,
            Instant revokedAt) {
    }

    /**
     * One administrator in full: the whole permission catalogue with a {@code granted} flag per entry (so an editor
     * is one list of switches), and {@code self} — whether this is the caller's own record, which the console uses
     * to hide the revoke button nobody may press on themselves.
     */
    record AdminDetailsView(
            UUID id,
            String email,
            String displayName,
            String status,
            List<PermissionGrant> permissions,
            boolean self,
            Instant createdAt,
            UUID createdBy,
            Instant updatedAt,
            UUID updatedBy,
            Instant revokedAt,
            UUID revokedBy) {
    }

    /** A permission as the catalogue lists it. */
    record PermissionView(String code, String label, String description) {
    }

    /** A catalogue entry with whether this admin holds it. */
    record PermissionGrant(String code, String label, String description, boolean granted) {
    }

    /** The id of an administrator just invited or promoted. */
    record Created(UUID id) {
    }
}
