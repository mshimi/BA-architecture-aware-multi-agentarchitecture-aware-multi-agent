package com.example.demo.excursionref.internal.domain.tag;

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
 * Aggregate root for a tag — an admin-defined, <strong>translatable</strong> keyword suppliers assign to
 * excursions (English-only until 2026-08; {@code TagNameI18nMigration} wraps the legacy plain-text names).
 * Identified by a UUID, with a unique slug that is <strong>frozen at creation</strong> (D1): the slug is a
 * stable reference key for storefront URLs/filters, so a rename changes only the display name — matching
 * the category / review-point / booking-field policy. Every mutation registers a
 * {@link ExcursionRefEvent.TagStateChanged}; content changes (create / rename) also register a
 * {@link ExcursionRefEvent.TagContentChanged}.
 */
@Entity
@Table(name = "excursion_tags")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Tag extends AbstractAggregateRoot<Tag> {

    @Id
    private UUID id;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> name;

    @Column(nullable = false, unique = true)
    private String slug;

    private boolean active;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;

    /** Register a new (inactive) tag. */
    public static Tag register(Translated<String> name, String slug, String createdBy) {
        Tag tag = new Tag();
        tag.id = UUID.randomUUID();
        tag.name = Objects.requireNonNull(name, "name");
        tag.slug = requireText(slug, "slug");
        tag.active = false;
        tag.createdBy = createdBy;
        Instant now = Instant.now();
        tag.createdAt = now;
        tag.updatedAt = now;
        tag.registerEvent(new ExcursionRefEvent.TagStateChanged(tag.id));
        tag.registerEvent(new ExcursionRefEvent.TagContentChanged(tag.id));
        return tag;
    }

    /** Replace the translated display name; the slug stays frozen (it is a stable reference key — D1). */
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

    public UUID id() {
        return id;
    }

    public String slug() {
        return slug;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new ExcursionRefEvent.TagStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new ExcursionRefEvent.TagContentChanged(id));
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
