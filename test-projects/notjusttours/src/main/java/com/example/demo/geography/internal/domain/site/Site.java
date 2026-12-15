package com.example.demo.geography.internal.domain.site;

import com.example.demo.geography.Activity;
import com.example.demo.geography.GeographyEvent;
import com.example.demo.geography.Sea;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslatedStringConverter;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a site — a dive site or island under a country (referenced by {@code countryId})
 * where safari / water-sport trips operate. Carries a translated name, a unique slug, coordinates, the
 * {@link Sea} it sits on, and the set of {@link Activity activities} available there. No cover image.
 * Every mutation registers a single {@link GeographyEvent.SiteStateChanged}.
 */
@Entity
@Table(name = "sites", indexes = @Index(name = "idx_sites_country", columnList = "country_id"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Site extends AbstractAggregateRoot<Site> {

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

    @Embedded
    private Coordinates coordinates;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Sea sea;

    // LAZY + @EntityGraph on the read finder (book audit tier 2 #4): the sites-cache load fetch-joins this
    // in one query; write-side access runs inside the handlers' transactions. @BatchSize stays as the
    // safety net for any stray lazy path (B5's original fix).
    @BatchSize(size = 50)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "site_activities", joinColumns = @JoinColumn(name = "site_id"))
    @Column(name = "activity")
    @Enumerated(EnumType.STRING)
    private Set<Activity> activities = new LinkedHashSet<>();

    private Instant createdAt;
    private Instant updatedAt;
    private @Nullable String createdBy;

    /** Add a new (inactive) site under {@code countryId}. Activities are de-duplicated (first-seen order). */
    public static Site add(UUID countryId, Translated<String> name, Sea sea, @Nullable Set<Activity> activities,
                           Coordinates coordinates, String slug, @Nullable String createdBy) {
        Site site = new Site();
        site.id = UUID.randomUUID();
        site.countryId = Objects.requireNonNull(countryId, "countryId");
        site.name = Objects.requireNonNull(name, "name");
        site.sea = Objects.requireNonNull(sea, "sea");
        site.coordinates = Objects.requireNonNull(coordinates, "coordinates");
        site.activities = copyActivities(activities);
        site.slug = requireSlug(slug);
        site.active = false;
        site.createdBy = createdBy;
        Instant now = Instant.now();
        site.createdAt = now;
        site.updatedAt = now;
        site.registerEvent(new GeographyEvent.SiteStateChanged(site.id));
        return site;
    }

    /** Change the display name. The slug is fixed at creation — a stable external identifier (D4). */
    public void rename(Translated<String> name) {
        this.name = Objects.requireNonNull(name, "name");
        touch();
    }

    public void setSea(Sea sea) {
        this.sea = Objects.requireNonNull(sea, "sea");
        touch();
    }

    public void setActivities(Set<Activity> activities) {
        this.activities = copyActivities(activities);
        touch();
    }

    public void setCoordinates(Coordinates coordinates) {
        this.coordinates = Objects.requireNonNull(coordinates, "coordinates");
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

    public UUID countryId() {
        return countryId;
    }

    public Translated<String> name() {
        return name;
    }

    public String slug() {
        return slug;
    }

    public boolean isActive() {
        return active;
    }

    public Coordinates coordinates() {
        return coordinates;
    }

    public Sea sea() {
        return sea;
    }

    public Set<Activity> activities() {
        return Set.copyOf(activities);
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new GeographyEvent.SiteStateChanged(id));
    }

    private static Set<Activity> copyActivities(@Nullable Set<Activity> activities) {
        return activities == null ? new LinkedHashSet<>() : new LinkedHashSet<>(activities);
    }

    private static String requireSlug(@Nullable String slug) {
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug is required");
        }
        return slug;
    }
}
