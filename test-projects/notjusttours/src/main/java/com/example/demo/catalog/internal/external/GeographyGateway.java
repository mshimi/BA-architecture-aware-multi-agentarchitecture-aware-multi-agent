package com.example.demo.catalog.internal.external;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.LocationView;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code geography} module — the single place the catalog module reads geography:
 * a pickup hotel's parent area, an area/city summary (for excursion cards and the accommodation context), a city's
 * full detail (name + parent country, for destination cards), a city's time zone (which decides every lead-time
 * and cancellation deadline for products there), and the {@code active()} re-checks the reference validator and
 * the area-deactivation listener need. Wraps {@link GeographyQueries}, confining {@code LocationView}
 * / {@code AreaView} / {@code CityView} / {@code CountryView}, and maps to catalog-owned
 * {@link AreaInfo}/{@link CityInfo}/{@link CityDetailInfo}.
 */
@Component("catalogGeographyGateway")
public class GeographyGateway {

    private final GeographyQueries geography;

    GeographyGateway(GeographyQueries geography) {
        this.geography = geography;
    }

    /** The parent area of a pickup location (hotel), if the location resolves. */
    public Optional<UUID> areaOfLocation(UUID locationId) {
        return geography.locationSummary(locationId).map(LocationView.Summary::areaId);
    }

    /** An area summary (identity + parent city + name), if it resolves. */
    public Optional<AreaInfo> areaSummary(UUID id) {
        return geography.areaSummary(id).map(GeographyGateway::toArea);
    }

    /** A city summary (identity + parent country + translated name), if it resolves. */
    public Optional<CityInfo> citySummary(UUID id) {
        return geography.citySummary(id).map(GeographyGateway::toCity);
    }

    /** Every city summary — the catalog filters these by id to resolve a page's cities in one call. */
    public List<CityInfo> cities() {
        return geography.cities().stream().map(GeographyGateway::toCity).toList();
    }

    /** The active cities in a country (used for the "nearby" accommodation tier). */
    public List<CityInfo> activeCitiesByCountry(UUID countryId) {
        return geography.activeCitiesByCountry(countryId).stream().map(GeographyGateway::toCity).toList();
    }

    /** A city's full detail (translated name, active flag, cover image and parent country id+name), if it resolves. */
    public Optional<CityDetailInfo> city(UUID id) {
        return geography.city(id).map(GeographyGateway::toCityDetail);
    }

    /** Whether a city exists and is active ({@code empty} when unknown) — the reference-validity re-check. */
    public Optional<Boolean> cityActive(UUID id) {
        return geography.city(id).map(CityView.Detail::active);
    }

    /** Whether an area exists and is active ({@code empty} when unknown) — the reference-validity re-check. */
    public Optional<Boolean> areaActive(UUID id) {
        return geography.area(id).map(AreaView.Detail::active);
    }

    /**
     * The IANA time zone a city's products run on — {@code empty} when the city does not resolve.
     *
     * <p>Reads the <em>summary</em>, not the detail: this is called on pricing and cancellation paths where the
     * parent country is dead weight. Kept as a {@code String} across the seam, exactly as geography stores it;
     * the caller parses it once, where a bad value can be reported against a known excursion.
     */
    public Optional<String> cityZoneId(UUID cityId) {
        return geography.citySummary(cityId).map(CityView.Summary::zoneId);
    }

    private static AreaInfo toArea(AreaView.Summary a) {
        return new AreaInfo(a.id(), a.cityId(), a.slug(), a.name());
    }

    private static CityInfo toCity(CityView.Summary c) {
        return new CityInfo(c.id(), c.countryId(), c.slug(), c.name(), c.zoneId());
    }

    private static CityDetailInfo toCityDetail(CityView.Detail c) {
        return new CityDetailInfo(c.id(), c.slug(), c.name(), c.active(), c.coverImageId(),
                c.country() == null ? null : c.country().id(),
                c.country() == null ? null : c.country().name(),
                c.country() == null ? null : c.country().isoCode());
    }

    /**
     * The catalog module's own view of a city summary: identity + parent {@code countryId} + translated
     * {@code name} + the {@code zoneId} its products run on.
     */
    public record CityInfo(UUID id, UUID countryId, String slug, Translated<String> name, String zoneId) {
    }

    /** The catalog module's own view of a city detail: translated {@code name}/{@code active}/cover + parent country id+name. */
    public record CityDetailInfo(UUID id, String slug, Translated<String> name, boolean active, UUID coverImageId,
            UUID countryId, Translated<String> countryName, String countryIsoCode) {
        public CityDetailInfo(UUID id, String slug, Translated<String> name, boolean active, UUID coverImageId,
                UUID countryId, Translated<String> countryName) {
            this(id, slug, name, active, coverImageId, countryId, countryName, null);
        }
    }

    /** The catalog module's own view of an area summary: identity + parent {@code cityId} + plain {@code name}. */
    public record AreaInfo(UUID id, UUID cityId, String slug, String name) {
    }
}
