package com.example.demo.analytics.internal.domain;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One recorded storefront excursion view — the raw analytics fact. Append-only: each view is its own row, so visit
 * counts (per excursion, per day, per visitor type…) are a fold over these. Carries the excursion, who viewed it
 * ({@code userId} + {@code visitorType} — {@code userId} may be null for an anonymous guest) and best-effort context
 * ({@code language} / {@code device} / {@code country}).
 */
@Entity
@Table(name = "excursion_visits", indexes = {
        @Index(name = "idx_excursion_visits_excursion", columnList = "excursion_id"),
        @Index(name = "idx_excursion_visits_user", columnList = "user_id"),
        @Index(name = "idx_excursion_visits_viewed_at", columnList = "viewed_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExcursionVisit {

    @Id
    private UUID id;

    @Column(name = "excursion_id", nullable = false)
    private UUID excursionId;

    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "visitor_type", nullable = false)
    private AnalyticsEvent.VisitorType visitorType;

    @Column(name = "language")
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(name = "device")
    private AnalyticsEvent.DeviceType device;

    @Column(name = "country")
    private String country;

    @Column(name = "viewed_at", nullable = false)
    private Instant viewedAt;

    private ExcursionVisit(UUID id, AnalyticsEvent.ExcursionViewed event) {
        this.id = id;
        this.excursionId = event.excursionId();
        this.userId = event.userId();
        this.visitorType = event.visitorType();
        this.language = clamp(event.language(), 32);
        this.device = event.device(); // nullable — unknown for a server-rendered view
        this.country = clamp(upper(event.country()), 8);
        this.viewedAt = event.occurredAt();
    }

    /**
     * Record a visit from the published {@link AnalyticsEvent.ExcursionViewed}. The free-text context fields
     * are clamped HERE, not just at the web edge: this listener runs after the beacon's transaction committed,
     * so an over-long value failing the insert would poison the event publication into an endless retry (F1) —
     * a truncated language tag is a better fact than a lost row.
     */
    public static ExcursionVisit from(AnalyticsEvent.ExcursionViewed event) {
        return new ExcursionVisit(Ids.newId(), event);
    }

    private static String clamp(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static String upper(String value) {
        return value == null ? null : value.toUpperCase(java.util.Locale.ROOT);
    }

    public UUID id() {
        return id;
    }

    public UUID excursionId() {
        return excursionId;
    }

    public UUID userId() {
        return userId;
    }

    public AnalyticsEvent.VisitorType visitorType() {
        return visitorType;
    }

    public String language() {
        return language;
    }

    public AnalyticsEvent.DeviceType device() {
        return device;
    }

    public String country() {
        return country;
    }

    public Instant viewedAt() {
        return viewedAt;
    }
}
