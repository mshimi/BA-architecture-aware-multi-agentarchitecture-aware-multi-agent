package com.example.demo.transferref.internal.domain.transferreviewpoint;

import com.example.demo.geography.LocationType;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.RouteRule;
import com.example.demo.transferref.TransferRefEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a transfer review point — an admin-defined rating topic for transfer reviews ("driver",
 * "punctuality", "flight pickup"). Identified by a UUID, with a unique slug (derived from the English label by
 * the handler), a translatable label, an icon key, a sort order and audit stamps. It starts inactive and is
 * made resolvable via {@link #activate()}.
 *
 * <p>What makes it different from the excursion review point it is otherwise a copy of: a point declares
 * <strong>which routes it applies to</strong> — a list of {@link RouteRule}s, each an exact
 * {@code start → target} place-type pair or the general rule (every transfer). An empty list means the point
 * applies nowhere: a way to park a point without deactivating it. Matching is {@link #appliesTo}.
 *
 * <p>Rules may be edited after reviews exist: the review module freezes the point ids on the review row when
 * it is opened, so old reviews keep asking exactly what they asked.
 *
 * <p>Every mutation registers a {@link TransferRefEvent.TransferReviewPointStateChanged}; content changes
 * (register / edit) additionally register a {@link TransferRefEvent.TransferReviewPointContentChanged}.
 */
@Entity
@Table(name = "transfer_review_points",
        uniqueConstraints = @UniqueConstraint(name = "uq_transfer_review_points_slug", columnNames = "slug"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferReviewPoint extends AbstractAggregateRoot<TransferReviewPoint> {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String slug;

    /** JSON, this module's convention for translated text (as on {@code TransferExtraContent}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Translated<String> label;

    @Column(name = "icon_key")
    private String iconKey;

    /** The routes this point applies to. Empty ⇒ it applies nowhere (a parked point). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "routes", nullable = false)
    private List<RouteRule> routes = List.of();

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;

    /** Register a new (inactive) transfer review point. */
    public static TransferReviewPoint register(Translated<String> label, String slug, String iconKey,
                                               List<RouteRule> routes, int sortOrder, String createdBy) {
        TransferReviewPoint point = new TransferReviewPoint();
        point.id = UUID.randomUUID();
        point.label = Objects.requireNonNull(label, "label");
        point.slug = requireSlug(slug);
        point.iconKey = normalize(iconKey);
        point.routes = normalizeRoutes(routes);
        point.sortOrder = sortOrder;
        point.active = false;
        point.createdBy = createdBy;
        Instant now = Instant.now();
        point.createdAt = now;
        point.updatedAt = now;
        point.contentTouched();
        return point;
    }

    /**
     * Edit the point with PATCH semantics: a {@code null} label / routes / sort order leaves that facet
     * untouched, a {@code null} icon keeps the current one and a blank one clears it, and an empty
     * {@code routes} list parks the point. Supplying nothing changes nothing and registers no event.
     */
    public void update(Translated<String> label, String iconKey, List<RouteRule> routes, Integer sortOrder) {
        boolean changed = false;
        if (label != null) {
            this.label = label;
            changed = true;
        }
        if (iconKey != null) {
            this.iconKey = normalize(iconKey);
            changed = true;
        }
        if (routes != null) {
            this.routes = normalizeRoutes(routes);
            changed = true;
        }
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
            changed = true;
        }
        if (changed) {
            contentTouched();
        }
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

    /**
     * Whether this point applies to a leg running {@code start → target} — an exact rule for that direction,
     * or a general rule. A point with no rules applies nowhere.
     */
    public boolean appliesTo(LocationType start, LocationType target) {
        return routes.stream().anyMatch(rule -> rule.matches(start, target));
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new TransferRefEvent.TransferReviewPointStateChanged(id));
    }

    /** A content change: the catch-all state event (via {@link #touch()}) plus the content-specific event. */
    private void contentTouched() {
        touch();
        registerEvent(new TransferRefEvent.TransferReviewPointContentChanged(id));
    }

    /**
     * Validate each rule ({@link RouteRule#of} rejects one-sided wildcards), canonicalize the general rule
     * and drop duplicates — keeping the order the admin sent, which is the order the rules are stored and
     * shown in.
     */
    private static List<RouteRule> normalizeRoutes(List<RouteRule> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        Set<RouteRule> unique = new LinkedHashSet<>();
        for (RouteRule rule : raw) {
            if (rule != null) {
                unique.add(RouteRule.of(rule.start(), rule.target()));
            }
        }
        return List.copyOf(unique);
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
