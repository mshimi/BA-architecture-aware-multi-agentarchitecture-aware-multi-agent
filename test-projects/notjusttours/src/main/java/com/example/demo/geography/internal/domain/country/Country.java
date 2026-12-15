package com.example.demo.geography.internal.domain.country;

import com.example.demo.geography.GeographyEvent;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslatedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a country — the top of the geography hierarchy. Identified by a UUID, with a unique
 * ISO 3166-1 alpha-2 code, a unique slug, a translated name, and an optional cover image (a loose media
 * reference). Every mutation registers a single {@link GeographyEvent.CountryStateChanged}.
 */
@Entity
@Table(name = "countries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Country extends AbstractAggregateRoot<Country> {

    @Id
    private UUID id;

    @Column(name = "iso_code", nullable = false, unique = true, length = 2)
    private String isoCode;

    @Column(nullable = false, unique = true)
    private String slug;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> name;

    private boolean active;

    @Column(name = "cover_image_id")
    private @Nullable UUID coverImageId;

    private Instant createdAt;
    private Instant updatedAt;
    private @Nullable String createdBy;

    /** Register a new (inactive) country. */
    public static Country register(String isoCode, Translated<String> name, String slug,
            @Nullable String createdBy) {
        Country country = new Country();
        country.id = UUID.randomUUID();
        country.isoCode = normalizeIso(isoCode);
        country.name = Objects.requireNonNull(name, "name");
        country.slug = requireSlug(slug);
        country.active = false;
        country.createdBy = createdBy;
        Instant now = Instant.now();
        country.createdAt = now;
        country.updatedAt = now;
        country.registerEvent(new GeographyEvent.CountryStateChanged(country.id));
        return country;
    }

    /** Change the display name. The slug is fixed at creation — a stable external identifier (D4). */
    public void rename(Translated<String> name) {
        this.name = Objects.requireNonNull(name, "name");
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

    public @Nullable UUID coverImageId() {
        return coverImageId;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new GeographyEvent.CountryStateChanged(id));
    }

    private static String normalizeIso(String isoCode) {
        Objects.requireNonNull(isoCode, "isoCode");
        String value = isoCode.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("ISO code must be two letters: " + isoCode);
        }
        return value;
    }

    private static String requireSlug(@Nullable String slug) {
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug is required");
        }
        return slug;
    }
}
