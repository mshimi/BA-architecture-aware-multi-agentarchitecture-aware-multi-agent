package com.example.demo.excursionref.internal.domain.category;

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
 * Aggregate root for a category — an admin-defined, translatable grouping for excursions. Identified by a
 * UUID, with a unique slug, a translated name, a sort order and an optional cover image (a loose media
 * reference). Every mutation registers a {@link ExcursionRefEvent.CategoryStateChanged}; content changes
 * (create / rename / cover image) also register a {@link ExcursionRefEvent.CategoryContentChanged}.
 */
@Entity
@Table(name = "excursion_categories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category extends AbstractAggregateRoot<Category> {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String slug;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> name;

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    @Column(name = "cover_image_id")
    private UUID coverImageId;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;

    /** Register a new (inactive) category. */
    public static Category register(Translated<String> name, String slug, int sortOrder, String createdBy) {
        Category category = new Category();
        category.id = UUID.randomUUID();
        category.name = Objects.requireNonNull(name, "name");
        category.slug = requireSlug(slug);
        category.sortOrder = sortOrder;
        category.active = false;
        category.createdBy = createdBy;
        Instant now = Instant.now();
        category.createdAt = now;
        category.updatedAt = now;
        category.registerEvent(new ExcursionRefEvent.CategoryStateChanged(category.id));
        category.registerEvent(new ExcursionRefEvent.CategoryContentChanged(category.id));
        return category;
    }

    public void rename(Translated<String> name) {
        this.name = Objects.requireNonNull(name, "name");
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

    /** Re-position the category in admin/storefront ordering. No-op when unchanged. */
    public void changeSortOrder(int sortOrder) {
        if (this.sortOrder != sortOrder) {
            this.sortOrder = sortOrder;
            touch();
        }
    }

    /**
     * Bulk re-sequencing: set the position WITHOUT registering a per-aggregate event. The reorder handler calls
     * this for every row of the list and publishes ONE batch {@code CategoriesReordered} for the whole transaction — a
     * per-item {@code StateChanged} would write N event_publication rows and trigger N no-op reconciliations in
     * catalog. Only a changed value dirties the row; single-item edits keep using {@link #changeSortOrder}.
     */
    public void reposition(int position) {
        if (this.sortOrder != position) {
            this.sortOrder = position;
            this.updatedAt = Instant.now();
        }
    }

    public void setCoverImage(UUID imageId) {
        this.coverImageId = Objects.requireNonNull(imageId, "imageId");
        contentTouched();
    }

    public void removeCoverImage() {
        this.coverImageId = null;
        contentTouched();
    }

    public UUID id() {
        return id;
    }

    public UUID coverImageId() {
        return coverImageId;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new ExcursionRefEvent.CategoryStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new ExcursionRefEvent.CategoryContentChanged(id));
    }

    private static String requireSlug(String slug) {
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug is required");
        }
        return slug;
    }
}
