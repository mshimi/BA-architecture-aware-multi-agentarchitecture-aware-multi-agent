package com.example.demo.support.internal.queries;

import com.example.demo.support.internal.domain.TicketAuditEntry;
import com.example.demo.support.internal.domain.TicketAuditType;
import java.time.Instant;
import java.util.UUID;

/** Read view of one audit-log entry (an admin metadata edit or a close). */
public record AuditView(TicketAuditType type, UUID actorAdminId, String fromValue, String toValue, Instant createdAt) {

    static AuditView from(TicketAuditEntry entry) {
        return new AuditView(entry.type(), entry.actorAdminId(), entry.fromValue(), entry.toValue(),
                entry.createdAt());
    }
}
