package com.example.demo.admin.internal.infrastructure;

import com.example.demo.admin.internal.domain.auditlog.AuditEntry;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Spring Data half of the audit trail's write side — save and the dedupe probe, deliberately nothing else. */
interface AuditEntryJpaRepository extends Repository<AuditEntry, UUID> {

    AuditEntry save(AuditEntry entry);

    boolean existsByDedupeKey(String dedupeKey);
}
