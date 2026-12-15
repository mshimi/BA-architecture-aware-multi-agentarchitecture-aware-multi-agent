package com.example.demo.admin.internal.queries.auditlog;

import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.admin.internal.domain.auditlog.AuditEntry;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only Spring Data half of the audit ledger — null-guarded JPQL like {@code AdminReadRepository},
 * with the actor's display name resolved by an entity join onto the {@code admins} table this same module
 * owns (null when the platform acted, or the admin record is gone).
 */
interface AuditReadRepository extends Repository<AuditEntry, UUID> {

    @Query("select e as entry, a.displayName as actorName from AuditEntry e "
            + "left join Admin a on a.userId = e.actorId "
            + "where (:action is null or e.action = :action) "
            + "and (:actorId is null or e.actorId = :actorId) "
            + "and (:targetId is null or e.targetId = :targetId) "
            // Always-bound instants, never null-guarded: Postgres cannot type a bare `? is null` for a
            // timestamptz parameter ("could not determine data type") — the caller passes EPOCH/far-future.
            + "and e.occurredAt >= :from and e.occurredAt < :till")
    Page<RowProjection> search(@Param("action") AuditAction action, @Param("actorId") UUID actorId,
            @Param("targetId") String targetId, @Param("from") Instant from, @Param("till") Instant till,
            Pageable pageable);

    interface RowProjection {
        AuditEntry getEntry();

        String getActorName();
    }
}
