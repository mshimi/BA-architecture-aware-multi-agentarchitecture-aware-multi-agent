package com.example.demo.content.internal.domain;

import com.example.demo.content.ContentEvent;
import com.example.demo.language.Language;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * A static page's per-locale editorial readiness for search indexing (SEO batch 3, option 3): flags, not
 * revisions — page saves stay live immediately, these only gate hreflang membership, sitemap locales and
 * indexability on the frontend. One row per registered page key; a page with no row reads as "English only"
 * once enforcement is on. English is implied and never stored.
 *
 * <p>Extends {@link AbstractAggregateRoot} so every save raises a {@link ContentEvent.PageReadinessChanged}
 * (published by the repository on {@code save}) — busting the frontend's forever-cached content the same way a
 * page save does.
 */
@Entity
@Table(name = "page_locale_readiness")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PageLocaleReadiness extends AbstractAggregateRoot<PageLocaleReadiness> {

    @Id
    @Column(name = "page_key")
    private String pageKey;

    /** Locales ready beyond implied English (never contains {@link Language#ENGLISH}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ready_locales")
    private Set<Language> readyLocales = new LinkedHashSet<>();

    @Version
    @Column(name = "version")
    private long version;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    public static PageLocaleReadiness of(String pageKey, Set<Language> locales, UUID updatedBy) {
        PageLocaleReadiness readiness = new PageLocaleReadiness();
        readiness.pageKey = pageKey;
        readiness.replaceLocales(locales, updatedBy);
        return readiness;
    }

    /** Replace the ready set wholesale; implied English is dropped rather than stored. */
    public void replaceLocales(Set<Language> locales, UUID updatedBy) {
        Set<Language> next = new LinkedHashSet<>(locales == null ? Set.of() : locales);
        next.remove(Language.ENGLISH);
        this.readyLocales = next;
        this.updatedAt = Instant.now();
        this.updatedBy = updatedBy;
        registerEvent(new ContentEvent.PageReadinessChanged(pageKey));
    }

    public String pageKey() {
        return pageKey;
    }

    public Set<Language> readyLocales() {
        return Set.copyOf(readyLocales);
    }
}
