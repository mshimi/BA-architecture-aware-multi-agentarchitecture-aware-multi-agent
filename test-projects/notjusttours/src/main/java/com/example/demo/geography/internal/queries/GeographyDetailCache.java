package com.example.demo.geography.internal.queries;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.CountryView;
import com.example.demo.geography.LocationView;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.SiteView;
import com.example.demo.geography.internal.external.PlaceBounds;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

/**
 * The cache boundary for the geography read side. Each method caches the full ordered {@code Detail} list for
 * one aggregate (one entry per cache); {@link GeographyQueriesHandler} derives every read — list, active-only,
 * by-parent, by-slug, by-type, search and stats — in memory from these lists. By-id lookups go through the
 * cached {@code id → Detail} indexes instead (Q5): {@code locations} is the hotel catalog and
 * {@code locationSummary(id)} sits on the booking-flow hot path, where a linear scan per pickup-hotel
 * resolution was O(n) several times per cart operation. Geography is bounded, admin-curated reference data,
 * so caching whole lists + indexes maximises hit rate.
 *
 * <p>A separate bean from the handler so the {@code @Cacheable} calls cross a proxy boundary (self-invocation
 * would bypass the cache aspect). For the same reason the derived methods ({@code *ById}, {@link #sites()})
 * reach the list caches through a lazily resolved <em>self proxy</em> rather than {@code this} — that is also
 * the Q6 fix: {@code sites()} used to re-query countries from the repository on every sites-cache miss.
 * Callers must treat the returned lists/maps as <strong>immutable</strong>. {@code Detail}s embed parent
 * <em>names</em>, so a parent change cascade-evicts descendant caches — see
 * {@link GeographyCacheEvictionListener}. Sites can't be a JPQL projection (their {@code activities}
 * collection), so {@link #sites()} assembles the {@code Detail}s from the entity + the cached country list.
 */
@Component
class GeographyDetailCache {

    private final CountryReadRepository countries;
    private final CityReadRepository cities;
    private final AreaReadRepository areas;
    private final LocationReadRepository locations;
    private final SiteReadRepository sites;
    private final ObjectProvider<GeographyDetailCache> self;

    GeographyDetailCache(CountryReadRepository countries, CityReadRepository cities, AreaReadRepository areas,
                         LocationReadRepository locations, SiteReadRepository sites,
                         ObjectProvider<GeographyDetailCache> self) {
        this.countries = countries;
        this.cities = cities;
        this.areas = areas;
        this.locations = locations;
        this.sites = sites;
        this.self = self;
    }

    @Cacheable(GeographyCaches.COUNTRIES)
    List<CountryView.Detail> countries() {
        return countries.findAllDetails();
    }

    @Cacheable(GeographyCaches.CITIES)
    List<CityView.Detail> cities() {
        return cities.findAllDetails();
    }

    @Cacheable(GeographyCaches.AREAS)
    List<AreaView.Detail> areas() {
        return areas.findAllDetails();
    }

    /**
     * GEO REFACTOR: each detail's ancestry is COMPOSED here, not joined — {@link LocationAncestry}
     * resolves the area from the location's coordinates against the cached area polygons (stored
     * {@code areaId} as legacy fallback), and a location inside a city but no drawn area still gets
     * its city by the same geometry. Unresolvable rows keep null ancestry instead of vanishing (the
     * old inner join dropped them) — an adopted Google place must be readable before its area is drawn.
     */
    @Cacheable(GeographyCaches.LOCATIONS)
    List<LocationView.Detail> locations() {
        List<AreaView.Detail> areas = proxy().areas();
        List<CityView.Detail> cities = proxy().cities();
        return locations.findAllRows().stream().map(row -> compose(row, areas, cities)).toList();
    }

    private static LocationView.Detail compose(LocationRow row, List<AreaView.Detail> areas,
            List<CityView.Detail> cities) {
        AreaView.Detail area = LocationAncestry.area(row.latitude(), row.longitude(), row.areaId(), areas);
        AreaView.Summary areaSummary = null;
        CityView.Summary citySummary = null;
        CountryView.Summary countrySummary = null;
        if (area != null) {
            areaSummary = new AreaView.Summary(area.id(), area.city().id(), area.slug(), area.sortOrder(), area.name());
            citySummary = area.city();
            countrySummary = area.country();
        } else {
            CityView.Detail city = LocationAncestry.city(row.latitude(), row.longitude(), cities);
            if (city != null) {
                citySummary = new CityView.Summary(city.id(), city.country().id(), city.slug(), city.sortOrder(),
                        city.name(), city.zoneId());
                countrySummary = city.country();
            }
        }
        return new LocationView.Detail(row.id(), row.slug(), row.active(), row.type(), row.name(), row.enName(),
                row.latitude(), row.longitude(), row.address(), row.phone(), areaSummary, citySummary, countrySummary);
    }

    @Cacheable(GeographyCaches.SITES)
    List<SiteView.Detail> sites() {
        Map<UUID, CountryView.Summary> countryById = proxy().countries().stream()
                .collect(Collectors.toMap(CountryView.Detail::id, GeographyDetailCache::toCountrySummary));
        return sites.findAllByOrderBySlugAsc().stream()
                .map(s -> new SiteView.Detail(s.id(), s.slug(), s.isActive(),
                        s.coordinates().lat(), s.coordinates().lng(), s.sea(), s.activities(), s.name(),
                        countryById.get(s.countryId())))
                .toList();
    }

    /**
     * The Google-autocomplete restriction rectangle: the bounding box over EVERY drawn city polygon —
     * suggestions can only come from the business's own ground. Empty when no city is drawn yet, which
     * switches the Google path off entirely. Cached (owner requirement) and evicted with the city caches.
     */
    @Cacheable(GeographyCaches.PLACES_BOUNDS)
    Optional<PlaceBounds> placesBounds() {
        double latMin = Double.MAX_VALUE;
        double lngMin = Double.MAX_VALUE;
        double latMax = -Double.MAX_VALUE;
        double lngMax = -Double.MAX_VALUE;
        boolean any = false;
        for (CityView.Detail city : proxy().cities()) {
            if (city.polygon() == null) {
                continue;
            }
            for (Polygon.Point p : city.polygon().ring()) {
                latMin = Math.min(latMin, p.lat());
                lngMin = Math.min(lngMin, p.lng());
                latMax = Math.max(latMax, p.lat());
                lngMax = Math.max(lngMax, p.lng());
                any = true;
            }
        }
        return any ? Optional.of(new PlaceBounds(latMin, lngMin, latMax, lngMax)) : Optional.empty();
    }

    // ── id → Detail indexes, derived from the cached lists (Q5) ─────────────────────────────────────

    @Cacheable(GeographyCaches.COUNTRIES_BY_ID)
    Map<UUID, CountryView.Detail> countriesById() {
        return byId(proxy().countries(), CountryView.Detail::id);
    }

    @Cacheable(GeographyCaches.CITIES_BY_ID)
    Map<UUID, CityView.Detail> citiesById() {
        return byId(proxy().cities(), CityView.Detail::id);
    }

    @Cacheable(GeographyCaches.AREAS_BY_ID)
    Map<UUID, AreaView.Detail> areasById() {
        return byId(proxy().areas(), AreaView.Detail::id);
    }

    @Cacheable(GeographyCaches.LOCATIONS_BY_ID)
    Map<UUID, LocationView.Detail> locationsById() {
        return byId(proxy().locations(), LocationView.Detail::id);
    }

    @Cacheable(GeographyCaches.SITES_BY_ID)
    Map<UUID, SiteView.Detail> sitesById() {
        return byId(proxy().sites(), SiteView.Detail::id);
    }

    /** The proxied self, so derived methods hit the list caches instead of re-querying (Q5/Q6). */
    private GeographyDetailCache proxy() {
        return self.getObject();
    }

    private static <D> Map<UUID, D> byId(List<D> details, Function<D, UUID> id) {
        return details.stream().collect(Collectors.toUnmodifiableMap(id, Function.identity()));
    }

    private static CountryView.Summary toCountrySummary(CountryView.Detail d) {
        return new CountryView.Summary(d.id(), d.isoCode(), d.slug(), d.name());
    }
}
