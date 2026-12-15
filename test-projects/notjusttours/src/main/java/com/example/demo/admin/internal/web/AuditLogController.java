package com.example.demo.admin.internal.web;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.admin.internal.queries.auditlog.AuditQueries;
import com.example.demo.admin.internal.queries.auditlog.AuditSearch;
import com.example.demo.shared.Page;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The trail's one window ({@code /api/admin/audit}) — read-only by nature, not just by convention: there
 * is no write endpoint to build, because the trail is written by listeners and nothing else. Gated by the
 * {@code VIEW_AUDIT_LOG} permission in {@code AdminApiRules}, the enum constant that waited for this
 * controller since the admin module shipped. An unknown {@code action} value 400s (enum binding), which
 * is honest — the ledger cannot be filtered by an act it never records.
 */
@RestController
@RequestMapping("/api/admin/audit")
class AuditLogController {

    private final AuditQueries queries;

    AuditLogController(AuditQueries queries) {
        this.queries = queries;
    }

    /** Newest first, always; every filter optional. Dates are business-calendar days, {@code till} inclusive. */
    @GetMapping
    Page<AuditQueries.AuditRow> list(
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate till,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return queries.search(new AuditSearch(action, actorId, targetId, from, till, page, size));
    }
}
