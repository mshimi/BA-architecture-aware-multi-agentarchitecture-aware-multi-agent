package com.example.demo.catalog.internal.domain.logs.content;

import com.example.demo.catalog.internal.domain.excursion.content.ExcursionContent;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * A persisted, point-in-time snapshot of an {@link com.example.demo.catalog.internal.domain.excursion.Excursion
 * Excursion}'s editorial {@link ExcursionContent} — the content history.
 *
 * <p><strong>Event-driven, append-only.</strong> This aggregate never publishes events; a listener writes one
 * new row each time the excursion fires {@code ExcursionEvent.ContentChanged}, carrying the full new snapshot.
 * Unlike the area-transfer log it has no active/inactive state: content is not added/removed but supersedes
 * itself, so each row is simply a version, ordered by {@code createdAt} (the newest is current). The snapshot
 * reuses the {@link ExcursionContent} embeddable, so it lands in the same six JSON(B) columns.
 */
@Entity
@Table(name = "excursion_content_log_entries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExcursionContentLogEntry {

    /** Version id — fresh per snapshot. */
    @Id
    @Column(name = "id")
    private UUID id;

    /** The excursion whose content this is a version of. */
    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    /** The content snapshot at this version (its parts map to JSON(B) columns). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "title", column = @Column(name = "content_title")),
        @AttributeOverride(name = "shortDescription", column = @Column(name = "content_short_description")),
        @AttributeOverride(name = "longDescription", column = @Column(name = "content_long_description")),
        @AttributeOverride(name = "meetingPoint", column = @Column(name = "content_meeting_point")),
        @AttributeOverride(name = "highlights", column = @Column(name = "content_highlights")),
        @AttributeOverride(name = "itinerary", column = @Column(name = "content_itinerary")),
        @AttributeOverride(name = "contentLanguages", column = @Column(name = "content_languages"))
    })
    private ExcursionContent content;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Record a new content version for the given excursion. */
    public static ExcursionContentLogEntry of(UUID excursionId, ExcursionContent content) {
        Objects.requireNonNull(excursionId, "excursionId must not be null");
        Objects.requireNonNull(content, "content must not be null");
        ExcursionContentLogEntry entry = new ExcursionContentLogEntry();
        entry.id = UUID.randomUUID();
        entry.excursionId = excursionId;
        entry.content = content;
        entry.createdAt = Instant.now();
        return entry;
    }
}
