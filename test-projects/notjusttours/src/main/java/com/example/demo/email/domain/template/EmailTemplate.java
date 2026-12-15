package com.example.demo.email.domain.template;

import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * An admin's override of one mail's wording.
 *
 * <p><strong>The kind is the id.</strong> No surrogate key: there is at most one row per
 * {@link EmailTemplateKind}, and the constant already names it. A row exists only once somebody has edited that
 * mail — until then it renders from {@code EmailTemplateDefaults}, so "no row" is a meaningful state and not a
 * gap: it says nobody has changed the shipped wording.
 *
 * <p><strong>Two kinds of version, and they answer different questions.</strong> {@link Version} is the
 * optimistic lock — two admins editing the same mail at once, the second gets a conflict instead of silently
 * erasing the first. {@code revision} is the human-facing counter that climbs on every publish, so support can
 * say "the wording changed at revision 4" without reading a timestamp.
 *
 * <p>Subject and body are {@link Translated} — one {@code jsonb} column each, keyed by language, exactly as the
 * catalog stores its translated content. Reading falls back to English (see {@link Translated#get}), which is
 * why English is required at save time and the other eleven are not.
 *
 * <p>Extends {@link AbstractAggregateRoot} so a save announces {@link EmailTemplateSaved} — the renderer's
 * cache listens for it, and a wording change must reach the next mail rather than the next restart.
 */
@Entity
@Table(name = "email_templates")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailTemplate extends AbstractAggregateRoot<EmailTemplate> {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 64, nullable = false)
    private EmailTemplateKind kind;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "subject", nullable = false)
    private Translated<String> subject;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "body", nullable = false)
    private Translated<String> body;

    /** Climbs on every publish — the number a human quotes. */
    @Column(name = "revision", nullable = false)
    private int revision;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    private EmailTemplate(EmailTemplateKind kind, TemplateCopy copy, UUID updatedBy) {
        this.kind = kind;
        this.revision = 1;
        apply(copy, updatedBy);
    }

    /** The first override of a mail that has been running on its built-in copy until now. */
    public static EmailTemplate firstOverride(EmailTemplateKind kind, TemplateCopy copy, UUID updatedBy) {
        return new EmailTemplate(kind, copy, updatedBy);
    }

    /** Replace the wording. The revision climbs; the caller has already validated the copy against the kind. */
    public void reword(TemplateCopy copy, UUID updatedBy) {
        this.revision += 1;
        apply(copy, updatedBy);
    }

    private void apply(TemplateCopy copy, UUID updatedBy) {
        this.subject = copy.subject();
        this.body = copy.body();
        this.updatedAt = Instant.now();
        this.updatedBy = updatedBy;
        registerEvent(new EmailTemplateSaved(kind));
    }

    public EmailTemplateKind kind() {
        return kind;
    }

    /** The saved wording, in the same shape a default ships in — so callers cannot tell the two apart. */
    public TemplateCopy copy() {
        return new TemplateCopy(subject, body);
    }

    public int revision() {
        return revision;
    }

    public long version() {
        return version;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public UUID updatedBy() {
        return updatedBy;
    }
}
