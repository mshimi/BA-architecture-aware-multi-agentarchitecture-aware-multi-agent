package com.example.demo.admin.internal.queries.auditlog;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import java.time.LocalDate;
import java.util.UUID;

/**
 * What the audit ledger can be narrowed by — normalised on construction, like {@code AdminSearch}. Dates
 * are business-calendar days (Cairo); the query side turns them into instants. Order is not a choice:
 * the trail always reads newest first, id tie-break.
 */
public record AuditSearch(AuditAction action, UUID actorId, String targetId, LocalDate from, LocalDate till,
        int page, int size) {

    public static final int MAX_SIZE = 200;
    public static final int DEFAULT_SIZE = 20;

    public AuditSearch {
        targetId = targetId == null || targetId.isBlank() ? null : targetId.trim();
        page = Math.max(0, page);
        size = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
    }
}
