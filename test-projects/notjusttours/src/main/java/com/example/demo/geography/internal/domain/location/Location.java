package com.example.demo.geography.internal.domain.location;

import com.example.demo.geography.GeographyEvent;
import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.i18n.TranslatedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a location. Carries a translated name, a {@link LocationType}, and optional contact
 * details (geographic coordinates, address, phone). Every mutation registers a single
 * {@link GeographyEvent.LocationStateChanged}.
 *
 * <p>GEO REFACTOR — the area link went HYBRID: which area a location belongs to is resolved dynamically
 * from its coordinates against the area polygons (read side), with the stored {@link #areaId} kept only
 * as the fallback for legacy rows. Admin/import creation still records an area; a location adopted from
 * the place lookup ({@link #addFromPlace}) stores none — its coordinates are the whole truth.
 */
@Entity
@Table(name = "locations", uniqueConstraints = @UniqueConstraint(columnNames = {"area_id", "slug"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Location extends AbstractAggregateRoot<Location> {

    @Id
    private UUID id;

    /** Legacy stored area — the read side's FALLBACK when polygon resolution finds nothing. Null on adopted places. */
    @Column(name = "area_id")
    private @Nullable UUID areaId;

    /**
     * The Google place id of an adopted place — set once at {@link #addFromPlace}, never changed. The
     * dedupe key that makes adopting the same hotel twice idempotent (unique partial index, V6).
     */
    @Column(name = "google_place_id")
    private @Nullable String googlePlaceId;

    @Convert(converter = TranslatedStringConverter.class)
    @Column(nullable = false, length = 4000)
    private Translated<String> name;

    /**
     * Denormalized plain-English display name — GEO REFACTOR step 1. Kept in step with {@link #name}
     * by the aggregate ({@link #add}, {@link #rename}); pre-existing rows were backfilled by the V2
     * migration with the same ENGLISH-or-alphabetical-fallback rule, and V3 made the column NOT NULL
     * once every row carried a value.
     */
    @Column(name = "en_name", nullable = false, length = 4000)
    private String enName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LocationType type;

    @Column(nullable = false)
    private String slug;

    /** Optional geographic point — both set together, or both null. Validated to lat ∈ [-90,90], lng ∈ [-180,180]. */
    @Column(name = "latitude")
    private @Nullable Double latitude;

    @Column(name = "longitude")
    private @Nullable Double longitude;

    @Column(length = 512)
    private @Nullable String address;

    private @Nullable String phone;

    private boolean active;

    private Instant createdAt;
    private Instant updatedAt;
    private @Nullable String createdBy;

    /**
     * Add a new location from a PLAIN display name — GEO REFACTOR: the translated name is built
     * from it, every language carrying the same value, so callers moving away from translations
     * need no {@link Translated} anymore while everything reading translations keeps working.
     */
    public static Location add(UUID areaId, String displayName, LocationType type, String slug,
                               @Nullable Double latitude, @Nullable Double longitude, @Nullable String address,
                               @Nullable String phone, @Nullable String createdBy) {
        return add(areaId, allLanguages(displayName), type, slug, latitude, longitude, address, phone, createdBy);
    }

    /** Add a new (inactive) location under {@code areaId}, with optional coordinates / address / phone. */
    public static Location add(UUID areaId, Translated<String> name, LocationType type, String slug,
                               @Nullable Double latitude, @Nullable Double longitude, @Nullable String address,
                               @Nullable String phone, @Nullable String createdBy) {
        validateCoordinates(latitude, longitude);
        Location location = new Location();
        location.id = UUID.randomUUID();
        location.areaId = Objects.requireNonNull(areaId, "areaId");
        location.name = Objects.requireNonNull(name, "name");
        location.enName = englishOrFallback(name);
        location.type = Objects.requireNonNull(type, "type");
        location.slug = requireSlug(slug);
        location.latitude = latitude;
        location.longitude = longitude;
        location.address = normalize(address);
        location.phone = normalize(phone);
        location.active = false;
        location.createdBy = createdBy;
        Instant now = Instant.now();
        location.createdAt = now;
        location.updatedAt = now;
        location.registerEvent(new GeographyEvent.LocationStateChanged(location.id));
        return location;
    }

    /**
     * Adopt a place found through the Google-backed lookup as OUR location: no stored area (the area is
     * resolved dynamically from the coordinates, which are therefore REQUIRED), the single name filling
     * every language, and — unlike every other factory — born ACTIVE: the traveller who just picked
     * their hotel must be able to use it immediately, and the ancestry-active read filter (Q1) would
     * hide an inactive row.
     */
    public static Location addFromPlace(String googlePlaceId, String displayName, LocationType type,
            String slug, double latitude, double longitude, @Nullable String address) {
        validateCoordinates(latitude, longitude);
        if (googlePlaceId == null || googlePlaceId.isBlank()) {
            throw new IllegalArgumentException("googlePlaceId is required");
        }
        Location location = new Location();
        location.id = UUID.randomUUID();
        location.areaId = null;
        location.googlePlaceId = googlePlaceId.strip();
        location.name = allLanguages(displayName);
        location.enName = englishOrFallback(location.name);
        location.type = Objects.requireNonNull(type, "type");
        location.slug = requireSlug(slug);
        location.latitude = latitude;
        location.longitude = longitude;
        location.address = normalize(address);
        location.active = true;
        location.createdBy = "place-lookup";
        Instant now = Instant.now();
        location.createdAt = now;
        location.updatedAt = now;
        location.registerEvent(new GeographyEvent.LocationStateChanged(location.id));
        return location;
    }

    /**
     * Attach the Google identity to a location that was created BY HAND before the lookup existed —
     * the adoption path found it by name and decided it is the same place. The id is set once and
     * never overwritten; coordinates and address only fill gaps (a hand-placed pin outranks Google's).
     * After this, the same suggestion resolves here forever instead of spawning a duplicate.
     */
    public void linkGooglePlace(String googlePlaceId, double latitude, double longitude,
            @Nullable String address) {
        if (this.googlePlaceId != null) {
            throw new IllegalStateException("location already carries a Google place id");
        }
        if (googlePlaceId == null || googlePlaceId.isBlank()) {
            throw new IllegalArgumentException("googlePlaceId is required");
        }
        validateCoordinates(latitude, longitude);
        this.googlePlaceId = googlePlaceId.strip();
        if (this.latitude == null) {
            this.latitude = latitude;
            this.longitude = longitude;
        }
        if (this.address == null) {
            this.address = normalize(address);
        }
        touch();
    }

    /**
     * GEO REFACTOR: rename from a PLAIN display name — every language takes the value, and the
     * SLUG follows the new name (owner decision: this path deliberately supersedes the
     * fixed-slug rule D4 of the {@link #rename(Translated) translated overload}; slug uniqueness
     * within the area remains the DB constraint's to enforce).
     */
    public void rename(String displayName) {
        this.name = allLanguages(displayName);
        this.enName = englishOrFallback(this.name);
        this.slug = requireSlug(Slugs.from(displayName));
        touch();
    }

    /** Change the display name. The slug is fixed at creation — a stable external identifier (D4). */
    public void rename(Translated<String> name) {
        this.name = Objects.requireNonNull(name, "name");
        this.enName = englishOrFallback(name);
        touch();
    }

    /**
     * Replace the contact details — coordinates (all-or-nothing, or both null to clear), address, phone —
     * with the same validation as {@link #add}. Before this, a typo'd address or a misplaced pin was
     * permanently stuck (A4).
     */
    public void updateContact(@Nullable Double latitude, @Nullable Double longitude, @Nullable String address,
            @Nullable String phone) {
        validateCoordinates(latitude, longitude);
        this.latitude = latitude;
        this.longitude = longitude;
        this.address = normalize(address);
        this.phone = normalize(phone);
        touch();
    }

    public void changeType(LocationType type) {
        this.type = Objects.requireNonNull(type, "type");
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

    /** The legacy STORED area — a fallback, not the truth; see the class note on hybrid resolution. */
    public @Nullable UUID areaId() {
        return areaId;
    }

    public @Nullable String googlePlaceId() {
        return googlePlaceId;
    }

    public LocationType type() {
        return type;
    }

    /** The denormalized plain-English name — never null; see the field note. */
    public String enName() {
        return enName;
    }

    public String slug() {
        return slug;
    }

    public @Nullable Double latitude() {
        return latitude;
    }

    public @Nullable Double longitude() {
        return longitude;
    }

    public @Nullable String address() {
        return address;
    }

    public @Nullable String phone() {
        return phone;
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new GeographyEvent.LocationStateChanged(id));
    }

    private static String requireSlug(@Nullable String slug) {
        if (slug == null || slug.isBlank()) {
            throw new IllegalArgumentException("slug is required");
        }
        return slug;
    }

    /** Coordinates are all-or-nothing, finite and range-checked: lat ∈ [-90,90], lng ∈ [-180,180]. */
    private static void validateCoordinates(@Nullable Double latitude, @Nullable Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new IllegalArgumentException("latitude and longitude must be provided together");
        }
        if (latitude == null) {
            return;
        }
        // isFinite first: every comparison with NaN is false, so NaN sailed through the range check —
        // reachable via the xlsx import, which parses coordinate cells with Double.parseDouble (D1).
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException(
                    "Invalid coordinates: lat must be in [-90,90], lng in [-180,180]");
        }
    }

    /** The display name in EVERY language — how a plain-string caller meets the translated column. */
    private static Translated<String> allLanguages(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("displayName is required");
        }
        String value = displayName.strip();
        Map<Language, String> all = new EnumMap<>(Language.class);
        for (Language language : Language.values()) {
            all.put(language, value);
        }
        return new Translated<>(all);
    }

    /**
     * ENGLISH, else the alphabetically-first other language — the exact rule the V2 backfill used
     * ({@code order by t.key} over the JSON's enum-name keys), so old and new rows agree. Never
     * null: a name with no translations at all is refused, keeping the NOT NULL column honest.
     */
    private static String englishOrFallback(Translated<String> name) {
        return name.getExact(Language.ENGLISH)
                .or(() -> name.raw().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(Enum::name)))
                        .map(Map.Entry::getValue)
                        .findFirst())
                .orElseThrow(() -> new IllegalArgumentException("name needs at least one translation"));
    }

    private static @Nullable String normalize(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
