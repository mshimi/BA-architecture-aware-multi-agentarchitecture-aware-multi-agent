package com.example.demo.admin.internal.domain.auditlog;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One privileged action, as the trail will tell it forever: who did what to whom, when. Created once,
 * never mutated — there are no setters, no {@code @Version} (nothing ever updates a row), and the
 * repository port has no delete. That absence of a write path IS the integrity guarantee; see
 * {@code docs/features/audit-log.md} §3 for what was deliberately left out (ip, diffs, hash chain).
 *
 * <p>{@code dedupeKey} makes the append idempotent under event redelivery: it is derived from the event's
 * own identity (action, target, actor, the event's instant), so a second delivery of the same event maps
 * to the same key and the unique constraint refuses the duplicate — a forensic trail must not count one
 * act twice. {@code detail} is a flat string map on purpose: no polymorphic payload family to version,
 * and a row written today deserializes unchanged in five years.
 */
@Entity
@Table(name = "audit_entries",
        uniqueConstraints = @UniqueConstraint(name = "uq_audit_entries_dedupe", columnNames = "dedupe_key"),
        indexes = {
                @Index(name = "idx_audit_entries_occurred", columnList = "occurred_at"),
                @Index(name = "idx_audit_entries_actor", columnList = "actor_id, occurred_at"),
                @Index(name = "idx_audit_entries_action", columnList = "action, occurred_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditEntry {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 64)
    private AuditAction action;

    /** The acting admin's iam id — {@code null} when the platform itself did it. */
    @Column(name = "actor_id")
    private UUID actorId;

    /** What kind of thing was acted on — a free string, because targets grow faster than actions. */
    @Column(name = "target_type", nullable = false, length = 64)
    private String targetType;

    /** The target's identity — a uuid or a human reference ({@code BKG-…}), verbatim. */
    @Column(name = "target_id", nullable = false, length = 255)
    private String targetId;

    /** What else the event knew — amounts, notes, reasons — as flat strings. Null values are dropped. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "detail")
    private Map<String, String> detail = new LinkedHashMap<>();

    /** The event's own clock — when the act happened. */
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    /** When the trail wrote it. */
    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "dedupe_key", nullable = false, length = 200)
    private String dedupeKey;

    /** The one way in. {@code detail} entries with null values are dropped rather than stored as "null". */
    public static AuditEntry record(AuditAction action, UUID actorId, String targetType, String targetId,
            Map<String, String> detail, Instant occurredAt, String dedupeKey) {
        AuditEntry entry = new AuditEntry();
        entry.id = Ids.newId();
        entry.action = Objects.requireNonNull(action, "action");
        entry.actorId = actorId;
        entry.targetType = Objects.requireNonNull(targetType, "targetType");
        entry.targetId = Objects.requireNonNull(targetId, "targetId");
        Map<String, String> kept = new LinkedHashMap<>();
        if (detail != null) {
            detail.forEach((key, value) -> {
                if (value != null && !value.isBlank()) {
                    kept.put(key, value);
                }
            });
        }
        entry.detail = kept;
        entry.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
        entry.recordedAt = Instant.now();
        entry.dedupeKey = Objects.requireNonNull(dedupeKey, "dedupeKey");
        return entry;
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public UUID id() {
        return id;
    }

    public AuditAction action() {
        return action;
    }

    public UUID actorId() {
        return actorId;
    }

    public String targetType() {
        return targetType;
    }

    public String targetId() {
        return targetId;
    }

    public Map<String, String> detail() {
        return Map.copyOf(detail);
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public Instant recordedAt() {
        return recordedAt;
    }

    public String dedupeKey() {
        return dedupeKey;
    }
}
