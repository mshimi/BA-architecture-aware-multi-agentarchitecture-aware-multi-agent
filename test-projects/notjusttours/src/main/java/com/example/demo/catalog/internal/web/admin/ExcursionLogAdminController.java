package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.queries.LogQueries;
import com.example.demo.catalog.internal.queries.views.AreaTransferLogRow;
import com.example.demo.catalog.internal.queries.views.CancellationPolicyLogRow;
import com.example.demo.catalog.internal.queries.views.ChildrenPolicyLogRow;
import com.example.demo.catalog.internal.queries.views.ContentLogRow;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin read API for one excursion's append-only history logs ({@code /api/admin/excursions/{excursionId}/logs};
 * ROLE_ADMIN) — the audit trail behind "who changed what": content versions, area-transfer rules, cancellation
 * and children policies. Newest-first, unpaged (histories are one row per version/rule/policy ever). An unknown
 * excursion id simply reads as empty histories — these are logs, not aggregates.
 */
@RestController
@RequestMapping("/api/admin/excursions/{excursionId}/logs")
class ExcursionLogAdminController {

    private final LogQueries logs;

    ExcursionLogAdminController(LogQueries logs) {
        this.logs = logs;
    }

    /** Every content version, newest first — the first entry mirrors the current content. */
    @GetMapping("/content")
    List<ContentLogRow> content(@PathVariable UUID excursionId) {
        return logs.contentHistory(excursionId);
    }

    /** Every transfer rule ever, newest first, removed rules included. */
    @GetMapping("/area-transfers")
    List<AreaTransferLogRow> areaTransfers(@PathVariable UUID excursionId) {
        return logs.areaTransferHistory(excursionId);
    }

    /** Every cancellation policy ever set, newest first, replaced ones included. */
    @GetMapping("/cancellation-policies")
    List<CancellationPolicyLogRow> cancellationPolicies(@PathVariable UUID excursionId) {
        return logs.cancellationPolicyHistory(excursionId);
    }

    /** Every children policy ever added, newest first, removed ones included. */
    @GetMapping("/children-policies")
    List<ChildrenPolicyLogRow> childrenPolicies(@PathVariable UUID excursionId) {
        return logs.childrenPolicyHistory(excursionId);
    }
}
