package com.example.demo.admin.internal.application.auditlog;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.admin.internal.domain.auditlog.AuditEntry;
import com.example.demo.admin.internal.domain.auditlog.AuditEntryRepository;
import com.example.demo.shared.annotations.UseCase;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append one entry to the trail — idempotently. The dedupe key is derived here from the event's own
 * identity (action, target, actor, the event's instant), so every redelivery of the same event computes
 * the same key: the lookup skips the obvious repeat and the unique constraint refuses the race. This is
 * the adminnotification module's known A4 defect (redelivery → duplicate rows), deliberately not
 * inherited — a forensic trail must not count one act twice.
 */
@UseCase
public class RecordAuditEntryUseCase {

    private final AuditEntryRepository entries;

    RecordAuditEntryUseCase(AuditEntryRepository entries) {
        this.entries = entries;
    }

    @Transactional
    public void execute(AuditAction action, UUID actorId, String targetType, String targetId,
            Map<String, String> detail, Instant occurredAt) {
        String dedupeKey = action + ":" + targetId + ":" + (actorId == null ? "-" : actorId) + ":"
                + occurredAt.toEpochMilli();
        if (entries.existsByDedupeKey(dedupeKey)) {
            return;
        }
        entries.save(AuditEntry.record(action, actorId, targetType, targetId, detail, occurredAt, dedupeKey));
    }
}
