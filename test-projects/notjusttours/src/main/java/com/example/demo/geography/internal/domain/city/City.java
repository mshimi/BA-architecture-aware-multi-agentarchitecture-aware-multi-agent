package com.example.demo.geography.internal.domain.city;

import com.example.demo.geography.GeographyEvent;
import com.example.demo.geography.Polygon;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslatedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a city under a country (referenced by {@code countryId}). Has a translated name, a
 * unique slug, a sort order, an optional cover image and — the one field that decides money — its
 * {@link #zoneId() time zone}. Every mutation registers a single {@link GeographyEvent.CityStateChanged}.
 *
 * <p><strong>Why the zone lives here.</strong> Everything a product's local time governs — a lead-time cutoff, a
 * cancellation deadline, an amendment window — is a fact about <em>where the product runs</em>, and that is its
 * city. Putting it on the excursion instead would mean re-entering the same zone for every product in Hurghada
 * and getting one of them wrong; an excursion that genuinely needs a different one overrides it.
 */
@Entity
@Table(name = "cities", indexes = @Index(name = "idx_cities_country", columnList = "country_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class City extends AbstractAggregateRoot<City> {

    @Id
    private UUID id;

    @Column(name = "country_id", nullable = false)
    private UUID countryId;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> name;

    @Column(nullable = false, unique = true)
    private String slug;

    private boolean active;

    @Column(name = "sort_order")
    private int sortOrder;

    @Column(name = "cover_image_id")
    private @Nullable UUID coverImageId;

    /**
     * The city's IANA time zone — the wall clock its products run on ({@code "Africa/Cairo"}, {@code "Europe/Madrid"}).
     *
     * <p>Stored as the id string rather than a {@link ZoneId} so the column is a plain {@code varchar} that jOOQ,
     * SQL and a human reading the table all understand. Validated on the way in ({@link #requireZone}), so a typo
     * fails at the edit rather than at some customer's cancellation months later.
     *
     * <p><strong>The {@code @ColumnDefault} is load-bearing, not decoration.</strong> Under {@code ddl-auto=update}
     * Hibernate adds a {@code not null} column with a bare {@code ALTER TABLE … ADD COLUMN}, which Postgres
     * <em>rejects</em> on a table that already has rows — and Hibernate logs that failure and carries on, so the
     * column would silently never appear in production while looking fine on an empty test database. The DDL
     * default makes the statement valid and backfills every existing city to the zone they were all implicitly on.
     */
    @Column(name = "zone_id", nullable = false, length = 64)
    @ColumnDefault("'Africa/Cairo'")
    private String zoneId;

    /**
     * The drawn city area — GEO REFACTOR. The COLUMN is nullable (owner decision: rows from
     * before the refactor keep NULL until an admin draws them; V4 only added the column, the
     * database was otherwise untouched). The NOT-NULL rule is Java's: {@link #add} refuses to
     * create a city without one.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "polygon")
    private Polygon polygon;

    private Instant createdAt;
    private Instant updatedAt;
    private @Nullable String createdBy;

    /** Add a new (inactive) city under {@code countryId}, running on {@code zoneId}, inside {@code polygon}. */
    public static City add(UUID countryId, Translated<String> name, String slug, int sortOrder, String zoneId,
            Polygon polygon, @Nullable String createdBy) {
        City city = new City();
        city.id = UUID.randomUUID();
        city.countryId = Objects.requireNonNull(countryId, "countryId");
        city.name = Objects.requireNonNull(name, "name");
        city.slug = requireSlug(slug);
        city.sortOrder = sortOrder;
        city.zoneId = requireZone(zoneId);
        city.polygon = Objects.requireNonNull(polygon, "polygon");
        city.active = false;
        city.createdBy = createdBy;
        Instant now = Instant.now();
        city.createdAt = now;
        city.updatedAt = now;
        city.registerEvent(new GeographyEvent.CityStateChanged(city.id));
        return city;
    }

    /** Change the display name. The slug is fixed at creation — a stable external identifier (D4). */
    public void rename(Translated<String> name) {
        this.name = Objects.requireNonNull(name, "name");
        touch();
    }

    /** The drawn area — {@code null} only on rows from before the refactor, until redrawn. */
    public @Nullable Polygon polygon() {
        return polygon;
    }

    /**
     * Draw (a pre-refactor row's first outline) or redraw the city polygon. That every existing area
     * stays inside the new outline is the handler's rule — it sees the areas, the aggregate does not.
     */
    public void redraw(Polygon polygon) {
        this.polygon = Objects.requireNonNull(polygon, "polygon");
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

    /**
     * Move the city to another time zone.
     *
     * <p>This changes when future deadlines fall for every product here, so it is a real operational act rather
     * than a label edit. Bookings already sold are unaffected: each froze its own zone at purchase.
     */
    public void moveToZone(String zoneId) {
        String validated = requireZone(zoneId);
        if (!validated.equals(this.zoneId)) {
            this.zoneId = validated;
            touch();
        }
    }

    public void setCoverImage(UUID imageId) {
        this.coverImageId = Objects.requireNonNull(imageId, "imageId");
        touch();
    }

    public void removeCoverImage() {
        this.coverImageId = null;
        touch();
    }

    public UUID id() {
        return id;
    }

    public String slug() {
        return slug;
    }

    public @Nullable UUID coverImageId() {
        return coverImageId;
    }

    /** The city's IANA zone id, e.g. {@code "Africa/Cairo"}. Never null. */
    public String zoneId() {
        return zoneId;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new GeographyEvent.CityStateChanged(id));
    }

    /** A real, resolvable IANA zone id — anything else is rejected here rather than stored and trusted. */
    private static String requireZone(@Nullable String zoneId) {
        if (zoneId == null || zoneId.isBlank()) {
            throw new IllegalArgumentException("zoneId is required");
        }
        try {
            // DateTimeException covers both a malformed id and ZoneRulesException (an id the JDK's tz database
            // does not know) — the latter is a subclass, so catching both would not compile.
            return ZoneId.of(zoneId.trim()).getId();
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("unknown time zone: " + zoneId, e);
        }
    }

    private static String requireSlug(@Nullable String slug) {
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug is required");
        }
        return slug;
    }
}
