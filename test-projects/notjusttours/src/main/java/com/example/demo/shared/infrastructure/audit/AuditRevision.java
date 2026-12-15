package com.example.demo.shared.infrastructure.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

/**
 * The one revision row every Envers audit table points at — the app-wide replacement for Envers' default
 * {@code REVINFO}, carrying WHO acted beside when. A persistence unit has exactly one revision entity, so
 * this lives in shared infrastructure rather than in the module that happened to audit first.
 *
 * <p>The actor is stamped by {@link AuditRevisionListener} from the JWT on the persisting thread — the
 * same source {@code JpaAuditingConfig} reads for {@code created_by}, so a revision and a row's audit
 * columns can never disagree about who it was. All three fields stay null for system work (listeners,
 * jobs, webhooks): a revision with no actor IS the record that the system did it.
 *
 * <p>{@code actorName} is denormalized on purpose. Names change and accounts die; the audit keeps what
 * was true at the moment of the act, and never needs a join to say it.
 */
@Entity
@Table(name = "audit_revisions")
@RevisionEntity(AuditRevisionListener.class)
public class AuditRevision {

    @Id
    @GeneratedValue
    @RevisionNumber
    @Column(name = "id")
    private int id;

    @RevisionTimestamp
    @Column(name = "at")
    private long timestamp;

    /** The JWT subject of whoever was authenticated — null when the system acted. */
    @Column(name = "actor_id")
    private UUID actorId;

    /** Their display name as the token carried it, frozen at the act. */
    @Column(name = "actor_name")
    private String actorName;

    /** The first ROLE_* authority, without the prefix — ADMIN, SUPPLIER, CUSTOMER, GUEST. */
    @Column(name = "actor_role", length = 32)
    private String actorRole;

    public int getId() {
        return id;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public UUID actorId() {
        return actorId;
    }

    public String actorName() {
        return actorName;
    }

    public String actorRole() {
        return actorRole;
    }

    void stamp(UUID actorId, String actorName, String actorRole) {
        this.actorId = actorId;
        this.actorName = actorName;
        this.actorRole = actorRole;
    }
}
