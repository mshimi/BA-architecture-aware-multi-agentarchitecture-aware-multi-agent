package com.example.demo.geography.internal.domain.area;

import com.example.demo.geography.GeographyEvent;
import com.example.demo.geography.Polygon;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for an area under a city (referenced by {@code cityId}). Its name is plain English (no
 * translation); its slug is unique within the city. Every mutation registers a single
 * {@link GeographyEvent.AreaStateChanged}.
 */
@Entity
@Table(name = "areas", uniqueConstraints = @UniqueConstraint(columnNames = {"city_id", "slug"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Area extends AbstractAggregateRoot<Area> {

    @Id
    private UUID id;

    @Column(name = "city_id", nullable = false)
    private UUID cityId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String slug;

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    /**
     * The drawn area — GEO REFACTOR, same posture as the city's: the COLUMN is nullable (rows
     * from before the refactor keep NULL until drawn; V5 only added the column), the NOT-NULL
     * rule is Java's — {@link #add} refuses an area without one.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "polygon")
    private Polygon polygon;

    private Instant createdAt;
    private Instant updatedAt;
    private @Nullable String createdBy;

    /** Add a new (inactive) area under {@code cityId}, inside {@code polygon}. */
    public static Area add(UUID cityId, String name, String slug, int sortOrder, Polygon polygon,
            @Nullable String createdBy) {
        Area area = new Area();
        area.id = UUID.randomUUID();
        area.cityId = Objects.requireNonNull(cityId, "cityId");
        area.name = requireText(name, "name");
        area.slug = requireText(slug, "slug");
        area.sortOrder = sortOrder;
        area.polygon = Objects.requireNonNull(polygon, "polygon");
        area.active = false;
        area.createdBy = createdBy;
        Instant now = Instant.now();
        area.createdAt = now;
        area.updatedAt = now;
        area.registerEvent(new GeographyEvent.AreaStateChanged(area.id));
        return area;
    }

    /** Change the display name. The slug is fixed at creation — a stable external identifier (D4). */
    public void rename(String name) {
        this.name = requireText(name, "name");
        touch();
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

    public UUID cityId() {
        return cityId;
    }

    public String name() {
        return name;
    }

    /** The drawn area — {@code null} only on rows from before the refactor, until redrawn. */
    public @Nullable Polygon polygon() {
        return polygon;
    }

    /**
     * Draw (a pre-refactor row's first outline) or redraw the area polygon. That it lies inside the
     * city's polygon is the handler's rule — it sees the city, the aggregate does not.
     */
    public void redraw(Polygon polygon) {
        this.polygon = Objects.requireNonNull(polygon, "polygon");
        touch();
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new GeographyEvent.AreaStateChanged(id));
    }

    private static String requireText(@Nullable String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
