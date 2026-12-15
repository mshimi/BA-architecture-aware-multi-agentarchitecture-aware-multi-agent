package com.example.demo.admin.internal.queries.auditlog;

import com.example.demo.shared.annotations.Queries;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * The audit ledger's read side. Order is fixed — newest first, id tie-break, so paging is deterministic —
 * and the date lenses are business-calendar days ({@code BusinessTime.ZONE}): "the 5th" on the screen
 * means the 5th in Cairo, {@code till} inclusive of its whole day.
 */
@Queries
@Transactional(readOnly = true)
public class AuditQueries {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));

    private final AuditReadRepository entries;

    AuditQueries(AuditReadRepository entries) {
        this.entries = entries;
    }

    /** The repository's instants are always bound (see its javadoc) — an open lens becomes EPOCH/far-future. */
    private static final Instant OPEN_FROM = Instant.EPOCH;
    private static final Instant OPEN_TILL = Instant.parse("9999-01-01T00:00:00Z");

    public com.example.demo.shared.Page<AuditRow> search(AuditSearch search) {
        Instant from = search.from() == null ? OPEN_FROM
                : search.from().atStartOfDay(BusinessTime.ZONE).toInstant();
        Instant till = search.till() == null ? OPEN_TILL
                : search.till().plusDays(1).atStartOfDay(BusinessTime.ZONE).toInstant();
        var page = entries.search(search.action(), search.actorId(), search.targetId(), from, till,
                PageRequest.of(search.page(), search.size(), NEWEST_FIRST));
        List<AuditRow> rows = page.getContent().stream()
                .map(row -> new AuditRow(row.getEntry().id(), row.getEntry().action().name(),
                        row.getEntry().actorId(), row.getActorName(), row.getEntry().targetType(),
                        row.getEntry().targetId(), row.getEntry().detail(), row.getEntry().occurredAt()))
                .toList();
        return new com.example.demo.shared.Page<>(rows, search.page(), search.size(), page.getTotalElements());
    }

    /** One ledger row — {@code actorName} resolved in-module; both actor fields null = the platform acted. */
    public record AuditRow(UUID id, String action, UUID actorId, String actorName, String targetType,
            String targetId, Map<String, String> detail, Instant occurredAt) {
    }
}
