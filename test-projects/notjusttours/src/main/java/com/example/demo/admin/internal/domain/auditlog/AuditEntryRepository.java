package com.example.demo.admin.internal.domain.auditlog;

/**
 * Persistence port for the trail — save and one existence probe, nothing else. No find-by-id, no delete:
 * reading happens on the query side, and an audit row that can be deleted is not an audit row.
 */
public interface AuditEntryRepository {

    AuditEntry save(AuditEntry entry);

    /** The redelivery guard's cheap first look; the unique constraint is the real one. */
    boolean existsByDedupeKey(String dedupeKey);
}
