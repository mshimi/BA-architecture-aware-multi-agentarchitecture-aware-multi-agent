package com.example.demo.admin.internal.web;

import com.example.demo.admin.AdminPermission;
import com.example.demo.admin.internal.queries.views.AdminRow;
import com.example.demo.admin.internal.web.views.AdminView;
import com.example.demo.shared.Page;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Turns the read rows into the console's shapes, spelling every permission out with its label and description. */
@Component
class AdminViewMapper {

    /** The whole catalogue, in declaration order. */
    List<AdminView.PermissionView> catalogue() {
        return AdminPermission.all().stream().map(AdminViewMapper::permission).toList();
    }

    Page<AdminView.AdminSummary> toPage(Page<AdminRow> rows) {
        return new Page<>(rows.items().stream().map(this::summary).toList(), rows.page(), rows.size(), rows.total());
    }

    AdminView.AdminSummary summary(AdminRow row) {
        return new AdminView.AdminSummary(row.userId(), row.email(), row.displayName(), row.status().name(),
                AdminPermission.all().stream().filter(row.permissions()::contains).map(AdminViewMapper::permission).toList(),
                row.createdAt(), row.revokedAt());
    }

    AdminView.AdminDetailsView details(AdminRow row, UUID callerId) {
        return new AdminView.AdminDetailsView(row.userId(), row.email(), row.displayName(), row.status().name(),
                AdminPermission.all().stream()
                        .map(p -> new AdminView.PermissionGrant(p.code(), p.label(), p.description(),
                                row.permissions().contains(p)))
                        .toList(),
                row.userId().equals(callerId),
                row.createdAt(), row.createdBy(), row.updatedAt(), row.updatedBy(), row.revokedAt(), row.revokedBy());
    }

    private static AdminView.PermissionView permission(AdminPermission p) {
        return new AdminView.PermissionView(p.code(), p.label(), p.description());
    }
}
