package com.example.demo.catalog.internal.domain.adminnotes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One admin-only note on an excursion — internal commentary (supplier quirks, negotiation state, caveats)
 * that must never reach a supplier or customer. Enforced structurally: nothing outside
 * {@code /api/admin/excursions/{id}/notes} ever reads this table, and no field of it joins any public or
 * supplier view.
 *
 * <p>Append + delete only (no edit — a typo is delete-and-retype). {@code authorName} is denormalized at
 * write time from the acting admin: catalog cannot join the admins table across the module boundary, and a
 * renamed admin keeping their old name on old notes is accepted, same as {@code excursions.published_by}.
 */
@Entity
@Table(name = "excursion_admin_notes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExcursionAdminNote {

    @Id
    @Column(name = "id")
    private UUID id;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "author_admin_id", nullable = false)
    private UUID authorAdminId;

    @Column(name = "author_name", nullable = false)
    private String authorName;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public static ExcursionAdminNote of(UUID excursionId, UUID authorAdminId, String authorName, String body) {
        ExcursionAdminNote note = new ExcursionAdminNote();
        note.id = UUID.randomUUID();
        note.excursionId = excursionId;
        note.authorAdminId = authorAdminId;
        note.authorName = authorName;
        note.body = body;
        note.createdAt = Instant.now();
        return note;
    }

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public String body() {
        return body;
    }

    public UUID authorAdminId() {
        return authorAdminId;
    }

    public String authorName() {
        return authorName;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
