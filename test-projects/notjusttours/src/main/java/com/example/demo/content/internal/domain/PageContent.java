package com.example.demo.content.internal.domain;

import com.example.demo.content.ContentEvent;
import com.example.demo.content.internal.domain.pages.Section;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * One editable storefront page — an ordered list of typed {@link Section}s, keyed by {@code pageKey} (e.g.
 * {@code home}) and persisted as a single JSON document ({@code jsonb}). The sections are polymorphic (each tagged
 * with its {@code type}); the order is the layout order. Upserted by key: at most one row per page, replaced
 * <strong>wholesale</strong> (the page is loaded and saved as a unit), with {@code @Version} optimistic locking.
 *
 * <p>Extends {@link AbstractAggregateRoot} so every save raises a {@link ContentEvent.PageContentSaved} (published by
 * the repository on {@code save}) — which busts the frontend's forever-cached content.
 */
@Entity
@Table(name = "page_contents")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PageContent extends AbstractAggregateRoot<PageContent> {

    @Id
    @Column(name = "page_key")
    private String pageKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sections")
    private List<Section> sections;

    @Version
    @Column(name = "version")
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    private PageContent(String pageKey, List<Section> sections, UUID updatedBy) {
        this.pageKey = pageKey;
        this.sections = sections == null ? new ArrayList<>() : new ArrayList<>(sections);
        stamp(updatedBy);
        registerEvent(new ContentEvent.PageContentSaved(pageKey));
    }

    public static PageContent of(String pageKey, List<Section> sections, UUID updatedBy) {
        return new PageContent(pageKey, sections, updatedBy);
    }

    /** Replace the whole ordered list of sections. */
    public void replaceSections(List<Section> newSections, UUID updatedBy) {
        this.sections = newSections == null ? new ArrayList<>() : new ArrayList<>(newSections);
        stamp(updatedBy);
        registerEvent(new ContentEvent.PageContentSaved(pageKey));
    }

    public String pageKey() {
        return pageKey;
    }

    public List<Section> sections() {
        return sections == null ? List.of() : List.copyOf(sections);
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public UUID updatedBy() {
        return updatedBy;
    }

    private void stamp(UUID updatedBy) {
        this.updatedBy = updatedBy;
        this.updatedAt = Instant.now();
    }
}
