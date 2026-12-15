package com.example.demo.admin.internal.queries.views;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.domain.admin.Admin;
import com.example.demo.admin.internal.domain.admin.AdminStatus;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * The read model of one administrator — everything the aggregate records, flattened into read-side values. Built
 * from the aggregate the read repository loads (a small table; no separate projection needed).
 */
public record AdminRow(
        UUID userId,
        String email,
        String displayName,
        AdminStatus status,
        Set<AdminPermission> permissions,
        Instant createdAt,
        UUID createdBy,
        Instant updatedAt,
        UUID updatedBy,
        Instant revokedAt,
        UUID revokedBy) {

    public static AdminRow from(Admin admin) {
        return new AdminRow(admin.userId(), admin.email(), admin.displayName(), admin.status(),
                Set.copyOf(admin.permissions()), admin.createdAt(), admin.createdBy(), admin.updatedAt(),
                admin.updatedBy(), admin.revokedAt(), admin.revokedBy());
    }
}
