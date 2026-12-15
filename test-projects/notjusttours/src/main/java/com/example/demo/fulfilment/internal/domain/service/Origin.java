package com.example.demo.fulfilment.internal.domain.service;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;

/**
 * Why a trip or ride exists at all. Without it, the second entry of a weather replacement, a party change and a
 * free goodwill gesture all read the same way — "another one appeared later".
 *
 * <p>Columns, not JSON: "everything given as goodwill in August" is a report, and it has to be indexable.
 */
@Embeddable
public class Origin {

    /** What brought it into being. */
    @Enumerated(EnumType.STRING)
    @Column(name = "origin_kind", length = 32)
    private Kind kind;

    /** Free text — {@code bad weather}, {@code party reduced} … the why behind the kind. */
    @Column(name = "origin_reason", length = 1000)
    private String reason;

    /** The trip or ride this one took over from — {@code null} for an {@link Kind#ORIGINAL}. */
    @Column(name = "replaces")
    private UUID replaces;

    /** When it was created. */
    @Column(name = "created_at")
    private Instant createdAt;

    /** Who created it, where a person did. */
    @Column(name = "created_by")
    private UUID createdBy;

    /** In what capacity. */
    @Enumerated(EnumType.STRING)
    @Column(name = "created_by_role", length = 32)
    private ActorRole createdByRole;

    /** The kinds of reason a trip or ride comes to exist. */
    public enum Kind {

        /** What was booked and paid for in the first place. */
        ORIGINAL,

        /** The customer changed something about another entry: the date, the party, the excursion itself. */
        AMENDMENT,

        /** Offered because the entry before it was called off and could not run. */
        REPLACEMENT,

        /** Given free to put something right; priced at nothing, costing the full amount. */
        GOODWILL
    }

    // ── the read surface ─────────────────────────────────────────────────────────────────────

    public Kind kind() {
        return kind;
    }

    public String reason() {
        return reason;
    }

    public UUID replaces() {
        return replaces;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public ActorRole createdByRole() {
        return createdByRole;
    }

    public static Origin of(Kind kind, String reason, UUID replaces, Instant createdAt, UUID createdBy,
            ActorRole createdByRole) {
        Origin origin = new Origin();
        origin.kind = kind;
        origin.reason = reason;
        origin.replaces = replaces;
        origin.createdAt = createdAt;
        origin.createdBy = createdBy;
        origin.createdByRole = createdByRole;
        return origin;
    }
}
