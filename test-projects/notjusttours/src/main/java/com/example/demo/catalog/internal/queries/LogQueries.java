package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.queries.views.AreaTransferLogRow;
import com.example.demo.catalog.internal.queries.views.CancellationPolicyLogRow;
import com.example.demo.catalog.internal.queries.views.ChildrenPolicyLogRow;
import com.example.demo.catalog.internal.queries.views.ContentLogRow;
import com.example.demo.shared.annotations.Queries;
import java.util.List;
import java.util.UUID;

/**
 * Read side for the catalog's append-only history logs — the audit trail the event listeners have been writing
 * since day one (content versions, area-transfer rules, cancellation policies, children policies), read back
 * per excursion as newest-first lists. Histories are small by construction (one row per version/rule/policy
 * ever), so nothing here is paged.
 */
@Queries
public class LogQueries {

    private final LogViewJooqRepository repository;

    LogQueries(LogViewJooqRepository repository) {
        this.repository = repository;
    }

    /** Every content version of the excursion, newest first — the first row mirrors the current content. */
    public List<ContentLogRow> contentHistory(UUID excursionId) {
        return repository.contentHistory(excursionId);
    }

    /** Every transfer rule that has ever existed on the excursion, newest first, removed rules included. */
    public List<AreaTransferLogRow> areaTransferHistory(UUID excursionId) {
        return repository.areaTransferHistory(excursionId);
    }

    /** Every cancellation policy ever set on the excursion, newest first, replaced ones included. */
    public List<CancellationPolicyLogRow> cancellationPolicyHistory(UUID excursionId) {
        return repository.cancellationPolicyHistory(excursionId);
    }

    /** Every children policy ever added to the excursion, newest first, removed ones included. */
    public List<ChildrenPolicyLogRow> childrenPolicyHistory(UUID excursionId) {
        return repository.childrenPolicyHistory(excursionId);
    }
}
