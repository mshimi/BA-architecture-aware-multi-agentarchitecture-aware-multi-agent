package com.example.demo.excursionref.internal.domain.reviewpoint;

import com.example.demo.excursionref.ExcursionRefEvent;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslatedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a review point — an admin-defined rating topic (food, guide, boat…). Identified by a
 * UUID, with a unique slug, a translatable label and an icon key. Every mutation registers a
 * {@link ExcursionRefEvent.ReviewPointStateChanged}; content changes (create / update) also register a
 * {@link ExcursionRefEvent.ReviewPointContentChanged}.
 */
@Entity
@Table(name = "excursion_review_points")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewPoint extends AbstractAggregateRoot<ReviewPoint> {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String slug;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> label;

    @Column(name = "icon_key")
    private String iconKey;

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;

    /** Register a new (inactive) review point. */
    public static ReviewPoint register(Translated<String> label, String slug, String iconKey, int sortOrder,
                                       String createdBy) {
        ReviewPoint point = new ReviewPoint();
        point.id = UUID.randomUUID();
        point.label = Objects.requireNonNull(label, "label");
        point.slug = requireSlug(slug);
        point.iconKey = normalize(iconKey);
        point.sortOrder = sortOrder;
        point.active = false;
        point.createdBy = createdBy;
        Instant now = Instant.now();
        point.createdAt = now;
        point.updatedAt = now;
        point.registerEvent(new ExcursionRefEvent.ReviewPointStateChanged(point.id));
        point.registerEvent(new ExcursionRefEvent.ReviewPointContentChanged(point.id));
        return point;
    }

    /**
     * Update the label and, optionally, the icon. PATCH semantics — an omitted ({@code null}) icon keeps
     * the current one; send a blank string to clear it explicitly. (Previously a {@code null} icon
     * silently cleared it.)
     */
    /** Re-position the point in admin/storefront ordering. No-op when unchanged. */
    public void changeSortOrder(int sortOrder) {
        if (this.sortOrder != sortOrder) {
            this.sortOrder = sortOrder;
            touch();
        }
    }

    /**
     * Bulk re-sequencing: set the position WITHOUT registering a per-aggregate event. The reorder handler calls
     * this for every row of the list and publishes ONE batch {@code ReviewPointsReordered} for the whole transaction — a
     * per-item {@code StateChanged} would write N event_publication rows and trigger N no-op reconciliations in
     * catalog. Only a changed value dirties the row; single-item edits keep using {@link #changeSortOrder}.
     */
    public void reposition(int position) {
        if (this.sortOrder != position) {
            this.sortOrder = position;
            this.updatedAt = Instant.now();
        }
    }

    public void update(Translated<String> label, String iconKey) {
        this.label = Objects.requireNonNull(label, "label");
        if (iconKey != null) {
            this.iconKey = normalize(iconKey);
        }
        contentTouched();
    }

    public void activate() {
        if (!active) {
            active = true;
            touch();
        }
    }

    public void deactivate() {
        if (active) {
            active = false;
            touch();
        }
    }

    public UUID id() {
        return id;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new ExcursionRefEvent.ReviewPointStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new ExcursionRefEvent.ReviewPointContentChanged(id));
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String requireSlug(String slug) {
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug is required");
        }
        return slug;
    }
}
