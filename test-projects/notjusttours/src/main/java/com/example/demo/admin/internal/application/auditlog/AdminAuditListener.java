package com.example.demo.admin.internal.application.auditlog;

import com.example.demo.admin.AdminEvent;
import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import java.util.Map;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The trail's first source, exactly as the design note promised: the admin module's own events — who
 * provisioned, re-permissioned or revoked whom. Concrete variants only, per the house rule; the actor is
 * {@code byAdminId} (null = the platform did it: a seed, a backfill, an event-provisioned admin).
 */
@Component
class AdminAuditListener {

    private static final String TARGET = "ADMIN";

    private final RecordAuditEntryUseCase record;

    AdminAuditListener(RecordAuditEntryUseCase record) {
        this.record = record;
    }

    @ApplicationModuleListener
    void on(AdminEvent.AdminProvisioned event) {
        record.execute(AuditAction.ADMIN_PROVISIONED, event.byAdminId(), TARGET,
                event.adminId().toString(), Map.of(), event.occurredAt());
    }

    @ApplicationModuleListener
    void on(AdminEvent.AdminPermissionsChanged event) {
        record.execute(AuditAction.ADMIN_PERMISSIONS_CHANGED, event.byAdminId(), TARGET,
                event.adminId().toString(), Map.of(), event.occurredAt());
    }

    @ApplicationModuleListener
    void on(AdminEvent.AdminRevoked event) {
        record.execute(AuditAction.ADMIN_REVOKED, event.byAdminId(), TARGET,
                event.adminId().toString(), Map.of(), event.occurredAt());
    }
}
