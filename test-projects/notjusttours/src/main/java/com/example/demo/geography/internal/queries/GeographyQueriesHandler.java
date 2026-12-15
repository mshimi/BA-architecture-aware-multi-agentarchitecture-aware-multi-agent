package com.example.demo.geography.internal.queries;

import com.example.demo.geography.AreaStats;
import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityStats;
import com.example.demo.geography.CityView;
import com.example.demo.geography.Counts;
import com.example.demo.geography.CountryStats;
import com.example.demo.geography.CountryView;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.GeographySearch;
import com.example.demo.geography.LocationStats;
import com.example.demo.geography.LocationView;
import com.example.demo.geography.PlaceSearch;
import com.example.demo.geography.PlaceView;
import com.example.demo.geography.SiteStats;
import com.example.demo.geography.SiteView;
import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import com.example.demo.shared.web.PageClamp;

/**
 * Read-side handler implementing the module's single {@link GeographyQueries}. Everything — lists, active-only,
 * by-parent, by-id, by-slug, by-type, search (filter / sort / paginate) and stats — is derived <strong>in
 * memory</strong> from the per-aggregate {@code Detail} lists cached by {@link GeographyDetailCache}. Each
 * {@code Detail} carries {@code active} plus the parent id (via its nested parent {@code Summary}), so it is the
 * single sufficient source; a {@code Summary} is the {@code Detail} minus the nested parent. The cached lists are
 * read-only, so every derivation goes through fresh streams and never mutates them.
 */
@Queries
class GeographyQueriesHandler implements GeographyQueries {

    /** Hard cap on the number of place-search rows returned, whatever the caller asks for. */
    static final int MAX_PLACE_RESULTS = 50;

    private final GeographyDetailCache cache;

    GeographyQueriesHandler(GeographyDetailCache cache) {
        this.cache = cache;
    }

    // ---- Country ----

    @Override
    public List<CountryView.Summary> countries() {
        return cache.countries().stream().map(GeographyQueriesHandler::toCountrySummary).toList();
    }

    @Override
    public List<CountryView.Summary> activeCountries() {
        return cache.countries().stream().filter(CountryView.Detail::active)
                .map(GeographyQueriesHandler::toCountrySummary).toList();
    }

    @Override
    public Page<CountryView> searchCountries(GeographySearch.Country criteria, boolean detailed) {
        GeographySearch.Country c = criteria != null ? criteria
                : new GeographySearch.Country(null, null, null, false, 0, 0);
        String query = normalize(c.query());
        GeographySearch.Country.Sort sort = c.sort() != null ? c.sort() : GeographySearch.Country.Sort.SLUG;

        List<CountryView.Detail> matched = cache.countries().stream()
                // active is a documented filter of this API (see GeographyQueries) and was accepted but never
                // applied — the admin list's Active/Hidden tabs got the same rows either way.
                .filter(d -> c.active() == null || d.active() == c.active())
                .filter(d -> query.isEmpty()
                        || d.isoCode().toLowerCase(Locale.ROOT).contains(query)
                        || d.slug().toLowerCase(Locale.ROOT).contains(query)
                        || nameMatches(d.name(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(CountryView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case ISO_CODE -> Comparator.comparing(CountryView.Detail::isoCode, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, GeographyQueriesHandler::toCountrySummary, c.page(), c.size());
    }

    @Override
    public Optional<CountryView.Summary> countrySummary(UUID id) {
        return countryDetail(id).map(GeographyQueriesHandler::toCountrySummary);
    }

    @Override
    public Optional<CountryView.Detail> country(UUID id) {
        return countryDetail(id);
    }

    @Override
    public Optional<CountryView.Summary> countryBySlug(String slug) {
        // Case-insensitive like every other slug filter in this handler (Q2) — generated slugs are lowercase.
        return cache.countries().stream().filter(d -> d.slug().equalsIgnoreCase(slug)).findFirst()
                .map(GeographyQueriesHandler::toCountrySummary);
    }

    private Optional<CountryView.Detail> countryDetail(UUID id) {
        return Optional.ofNullable(cache.countriesById().get(id)); // O(1) via the cached index (Q5)
    }

    private static CountryView.Summary toCountrySummary(CountryView.Detail d) {
        return new CountryView.Summary(d.id(), d.isoCode(), d.slug(), d.name());
    }

    // ---- City ----

    @Override
    public List<CityView.Summary> cities() {
        return cache.cities().stream().map(GeographyQueriesHandler::toCitySummary).toList();
    }

    @Override
    public Page<CityView> searchCities(GeographySearch.City criteria, boolean detailed) {
        GeographySearch.City c = criteria != null ? criteria
                : new GeographySearch.City(null, null, null, null, null, false, 0, 0);
        String query = normalize(c.query());
        GeographySearch.City.Sort sort = c.sort() != null ? c.sort() : GeographySearch.City.Sort.SORT_ORDER;

        UUID countryId = c.countryId();
        if (countryId == null && notBlank(c.countrySlug())) {
            Optional<UUID> resolved = cache.countries().stream()
                    .filter(d -> d.slug().equalsIgnoreCase(c.countrySlug())).map(CountryView.Detail::id).findFirst();
            if (resolved.isEmpty()) {
                return new Page<>(List.of(), normPage(c.page()), normSize(c.size()), 0);
            }
            countryId = resolved.get();
        }
        UUID effectiveCountryId = countryId;

        List<CityView.Detail> matched = cache.cities().stream()
                .filter(d -> c.active() == null || d.active() == c.active())
                .filter(d -> effectiveCountryId == null || d.country().id().equals(effectiveCountryId))
                .filter(d -> query.isEmpty() || d.slug().toLowerCase(Locale.ROOT).contains(query) || nameMatches(d.name(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(CityView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case SORT_ORDER -> Comparator.comparingInt(CityView.Detail::sortOrder)
                            .thenComparing(CityView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, GeographyQueriesHandler::toCitySummary, c.page(), c.size());
    }

    @Override
    public List<CityView.Summary> citiesByCountry(UUID countryId) {
        return cache.cities().stream()
                .filter(d -> d.country().id().equals(countryId))
                .sorted(CITY_BY_PARENT)
                .map(GeographyQueriesHandler::toCitySummary).toList();
    }

    @Override
    public List<CityView.Summary> activeCitiesByCountry(UUID countryId) {
        return cache.cities().stream()
                .filter(d -> d.country().id().equals(countryId)).filter(CityView.Detail::active)
                .sorted(CITY_BY_PARENT)
                .map(GeographyQueriesHandler::toCitySummary).toList();
    }

    @Override
    public Optional<CityView.Summary> citySummary(UUID id) {
        return cityDetail(id).map(GeographyQueriesHandler::toCitySummary);
    }

    @Override
    public Optional<CityView.Detail> city(UUID id) {
        return cityDetail(id);
    }

    private Optional<CityView.Detail> cityDetail(UUID id) {
        return Optional.ofNullable(cache.citiesById().get(id));
    }

    private static final Comparator<CityView.Detail> CITY_BY_PARENT =
            Comparator.comparingInt(CityView.Detail::sortOrder)
                    .thenComparing(CityView.Detail::slug, String.CASE_INSENSITIVE_ORDER);

    private static CityView.Summary toCitySummary(CityView.Detail d) {
        return new CityView.Summary(d.id(), d.country().id(), d.slug(), d.sortOrder(), d.name(), d.zoneId());
    }

    // ---- Area ----

    @Override
    public List<AreaView.Summary> areas() {
        return cache.areas().stream().map(GeographyQueriesHandler::toAreaSummary).toList();
    }

    @Override
    public Page<AreaView> searchAreas(GeographySearch.Area criteria, boolean detailed) {
        GeographySearch.Area c = criteria != null ? criteria
                : new GeographySearch.Area(null, null, null, null, null, false, 0, 0);
        String query = normalize(c.query());
        GeographySearch.Area.Sort sort = c.sort() != null ? c.sort() : GeographySearch.Area.Sort.SORT_ORDER;

        UUID cityId = c.cityId();
        if (cityId == null && notBlank(c.citySlug())) {
            Optional<UUID> resolved = cache.cities().stream()
                    .filter(d -> d.slug().equalsIgnoreCase(c.citySlug())).map(CityView.Detail::id).findFirst();
            if (resolved.isEmpty()) {
                return new Page<>(List.of(), normPage(c.page()), normSize(c.size()), 0);
            }
            cityId = resolved.get();
        }
        UUID effectiveCityId = cityId;

        List<AreaView.Detail> matched = cache.areas().stream()
                .filter(d -> c.active() == null || d.active() == c.active())
                .filter(d -> effectiveCityId == null || d.city().id().equals(effectiveCityId))
                .filter(d -> query.isEmpty()
                        || d.slug().toLowerCase(Locale.ROOT).contains(query)
                        || d.name().toLowerCase(Locale.ROOT).contains(query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(AreaView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case SORT_ORDER -> Comparator.comparingInt(AreaView.Detail::sortOrder)
                            .thenComparing(AreaView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, GeographyQueriesHandler::toAreaSummary, c.page(), c.size());
    }

    @Override
    public List<AreaView.Summary> areasByCity(UUID cityId) {
        return cache.areas().stream()
                .filter(d -> d.city().id().equals(cityId))
                .sorted(AREA_BY_PARENT)
                .map(GeographyQueriesHandler::toAreaSummary).toList();
    }

    @Override
    public List<AreaView.Summary> activeAreasByCity(UUID cityId) {
        return cache.areas().stream()
                .filter(d -> d.city().id().equals(cityId)).filter(AreaView.Detail::active)
                .sorted(AREA_BY_PARENT)
                .map(GeographyQueriesHandler::toAreaSummary).toList();
    }

    @Override
    public Optional<AreaView.Summary> areaSummary(UUID id) {
        return areaDetail(id).map(GeographyQueriesHandler::toAreaSummary);
    }

    @Override
    public Optional<AreaView.Detail> area(UUID id) {
        return areaDetail(id);
    }

    private Optional<AreaView.Detail> areaDetail(UUID id) {
        return Optional.ofNullable(cache.areasById().get(id));
    }

    private static final Comparator<AreaView.Detail> AREA_BY_PARENT =
            Comparator.comparingInt(AreaView.Detail::sortOrder)
                    .thenComparing(AreaView.Detail::slug, String.CASE_INSENSITIVE_ORDER);

    private static AreaView.Summary toAreaSummary(AreaView.Detail d) {
        return new AreaView.Summary(d.id(), d.city().id(), d.slug(), d.sortOrder(), d.name());
    }

    // ---- Location ----

    @Override
    public List<LocationView.Summary> locations() {
        return cache.locations().stream().map(GeographyQueriesHandler::toLocationSummary).toList();
    }

    @Override
    public Page<LocationView> searchLocations(GeographySearch.Location criteria, boolean detailed) {
        GeographySearch.Location c = criteria != null
                ? criteria : new GeographySearch.Location(null, null, null, null, null, null, false, 0, 0);
        String query = normalize(c.query());
        GeographySearch.Location.Sort sort = c.sort() != null ? c.sort() : GeographySearch.Location.Sort.SLUG;

        // Area filter: explicit id wins; otherwise resolve slug to all areas with it (area slugs are unique
        // only within a city). Unknown id/slug ⇒ empty page.
        Set<UUID> areaIds = null;
        if (c.areaId() != null) {
            areaIds = Set.of(c.areaId());
        } else if (notBlank(c.areaSlug())) {
            areaIds = cache.areas().stream()
                    .filter(a -> a.slug().equalsIgnoreCase(c.areaSlug())).map(AreaView.Detail::id)
                    .collect(Collectors.toUnmodifiableSet());
            if (areaIds.isEmpty()) {
                return new Page<>(List.of(), normPage(c.page()), normSize(c.size()), 0);
            }
        }
        Set<UUID> filterIds = areaIds;

        List<LocationView.Detail> matched = cache.locations().stream()
                .filter(d -> c.active() == null || d.active() == c.active())
                .filter(d -> filterIds == null || (d.area() != null && filterIds.contains(d.area().id())))
                .filter(d -> c.type() == null || d.type() == c.type())
                .filter(d -> query.isEmpty() || d.slug().toLowerCase(Locale.ROOT).contains(query) || nameMatches(d.name(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(LocationView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case TYPE -> Comparator.comparing((LocationView.Detail d) -> d.type().name())
                            .thenComparing(LocationView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, GeographyQueriesHandler::toLocationSummary, c.page(), c.size());
    }

    @Override
    public List<LocationView.Summary> locationsByArea(UUID areaId) {
        return cache.locations().stream().filter(d -> inArea(d, areaId))
                .map(GeographyQueriesHandler::toLocationSummary).toList();
    }

    @Override
    public List<LocationView.Summary> activeLocationsByArea(UUID areaId) {
        return cache.locations().stream().filter(d -> inArea(d, areaId)).filter(LocationView.Detail::active)
                .map(GeographyQueriesHandler::toLocationSummary).toList();
    }

    /** The RESOLVED area (hybrid rule, composed into the detail) — null for a not-yet-placeable location. */
    private static boolean inArea(LocationView.Detail d, UUID areaId) {
        return d.area() != null && d.area().id().equals(areaId);
    }

    @Override
    public Optional<LocationView.Summary> locationSummary(UUID id) {
        return locationDetail(id).map(GeographyQueriesHandler::toLocationSummary);
    }

    @Override
    public Optional<LocationView.Detail> location(UUID id) {
        return locationDetail(id);
    }

    private Optional<LocationView.Detail> locationDetail(UUID id) {
        // The hotel catalog — resolved per pickup hotel on the cart/booking hot path; O(1) matters here (Q5).
        return Optional.ofNullable(cache.locationsById().get(id));
    }

    private static LocationView.Summary toLocationSummary(LocationView.Detail d) {
        return new LocationView.Summary(d.id(), d.area() == null ? null : d.area().id(),
                d.slug(), d.type(), d.name(), d.enName());
    }

    // ---- Site ----

    @Override
    public List<SiteView.Summary> sites() {
        return cache.sites().stream().map(GeographyQueriesHandler::toSiteSummary).toList();
    }

    @Override
    public List<SiteView.Summary> sitesByCountry(UUID countryId) {
        return cache.sites().stream().filter(d -> d.country().id().equals(countryId))
                .map(GeographyQueriesHandler::toSiteSummary).toList();
    }

    @Override
    public List<SiteView.Summary> activeSitesByCountry(UUID countryId) {
        return cache.sites().stream().filter(d -> d.country().id().equals(countryId)).filter(SiteView.Detail::active)
                .map(GeographyQueriesHandler::toSiteSummary).toList();
    }

    @Override
    public Optional<SiteView.Summary> siteSummary(UUID id) {
        return siteDetail(id).map(GeographyQueriesHandler::toSiteSummary);
    }

    @Override
    public Optional<SiteView.Detail> site(UUID id) {
        return siteDetail(id);
    }

    @Override
    public Page<SiteView> searchSites(GeographySearch.Site criteria, boolean detailed) {
        GeographySearch.Site c = criteria != null
                ? criteria : new GeographySearch.Site(null, null, null, null, null, null, null, false, 0, 0);
        String query = normalize(c.query());
        GeographySearch.Site.Sort sort = c.sort() != null ? c.sort() : GeographySearch.Site.Sort.SLUG;

        UUID countryId = c.countryId();
        if (countryId == null && notBlank(c.countrySlug())) {
            Optional<UUID> resolved = cache.countries().stream()
                    .filter(d -> d.slug().equalsIgnoreCase(c.countrySlug())).map(CountryView.Detail::id).findFirst();
            if (resolved.isEmpty()) {
                return new Page<>(List.of(), normPage(c.page()), normSize(c.size()), 0);
            }
            countryId = resolved.get();
        }
        UUID effectiveCountryId = countryId;

        List<SiteView.Detail> matched = cache.sites().stream()
                .filter(d -> c.active() == null || d.active() == c.active())
                .filter(d -> effectiveCountryId == null || d.country().id().equals(effectiveCountryId))
                .filter(d -> c.sea() == null || d.sea() == c.sea())
                .filter(d -> c.activity() == null || d.activities().contains(c.activity()))
                .filter(d -> query.isEmpty() || d.slug().toLowerCase(Locale.ROOT).contains(query) || nameMatches(d.name(), query))
                .sorted(direction(switch (sort) {
                    case SLUG -> Comparator.comparing(SiteView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                    case SEA -> Comparator.comparing((SiteView.Detail d) -> d.sea().name())
                            .thenComparing(SiteView.Detail::slug, String.CASE_INSENSITIVE_ORDER);
                }, c.desc()))
                .toList();
        return page(matched, detailed, GeographyQueriesHandler::toSiteSummary, c.page(), c.size());
    }

    private Optional<SiteView.Detail> siteDetail(UUID id) {
        return Optional.ofNullable(cache.sitesById().get(id));
    }

    private static SiteView.Summary toSiteSummary(SiteView.Detail d) {
        return new SiteView.Summary(d.id(), d.country().id(), d.slug(), d.sea(), d.name());
    }

    // ---- Stats (aggregate counts for the admin dashboard) ----

    @Override
    public CountryStats countryStats(UUID countryId) {
        Counts countryCounts = countsOf(cache.countries(), CountryView.Detail::active);
        Counts cityCounts = countryId == null ? null
                : countsOf(cache.cities(), d -> d.country().id().equals(countryId), CityView.Detail::active);
        return new CountryStats(countryCounts, cityCounts);
    }

    @Override
    public CityStats cityStats(UUID cityId) {
        Counts cityCounts = countsOf(cache.cities(), CityView.Detail::active);
        Counts areaCounts = cityId == null ? null
                : countsOf(cache.areas(), d -> d.city().id().equals(cityId), AreaView.Detail::active);
        return new CityStats(cityCounts, areaCounts);
    }

    @Override
    public AreaStats areaStats(UUID areaId) {
        Counts areaCounts = countsOf(cache.areas(), AreaView.Detail::active);
        Counts locationCounts = areaId == null ? null
                : countsOf(cache.locations(), d -> inArea(d, areaId), LocationView.Detail::active);
        return new AreaStats(areaCounts, locationCounts);
    }

    @Override
    public LocationStats locationStats(UUID areaId) {
        Counts locationCounts = areaId == null
                ? countsOf(cache.locations(), LocationView.Detail::active)
                : countsOf(cache.locations(), d -> inArea(d, areaId), LocationView.Detail::active);
        return new LocationStats(locationCounts);
    }

    @Override
    public SiteStats siteStats(UUID countryId) {
        Counts siteCounts = countryId == null
                ? countsOf(cache.sites(), SiteView.Detail::active)
                : countsOf(cache.sites(), d -> d.country().id().equals(countryId), SiteView.Detail::active);
        return new SiteStats(siteCounts);
    }

    // ---- shared helpers ----

    // ---- Places (merged hotels + cities) ----

    /**
     * GEO REFACTOR: was a native {@code UNION ALL} joining the stored {@code area_id} ancestry — with
     * the hybrid rule the ancestry lives in the composed cached details, so the place search joined
     * every other read in memory. The Q1 rule survives translated: a location shows only when its
     * RESOLVED city (and that city's country) is active — and a resolved area, when there is one, must
     * be active too; a location with no resolvable city at all has no ancestry to display and stays out
     * of the public picker.
     */
    @Override
    public List<PlaceView> searchPlaces(PlaceSearch criteria, int limit) {
        PlaceSearch.Scope scope = criteria.scope() == null ? PlaceSearch.Scope.BOTH : criteria.scope();
        String query = normalize(criteria.query());
        Set<com.example.demo.geography.LocationType> types = criteria.locationTypes();
        int max = Math.max(1, Math.min(limit, MAX_PLACE_RESULTS));

        List<PlaceView> merged = new java.util.ArrayList<>();
        if (scope != PlaceSearch.Scope.CITIES_ONLY) {
            var areasById = cache.areasById();
            var citiesById = cache.citiesById();
            var countriesById = cache.countriesById();
            cache.locations().stream()
                    .filter(LocationView.Detail::active)
                    .filter(d -> ancestryActive(d, areasById, citiesById, countriesById))
                    .filter(d -> types == null || types.isEmpty() || types.contains(d.type()))
                    .filter(d -> query.isEmpty()
                            || d.slug().toLowerCase(Locale.ROOT).contains(query) || nameMatches(d.name(), query))
                    .map(d -> new PlaceView(PlaceView.Kind.LOCATION, d.id(), d.slug(), d.name(), d.enName(),
                            d.type(), d.city().id(), d.city().name(),
                            d.area() == null ? null : d.area().id(),
                            d.area() == null ? null : d.area().name(),
                            d.country().id(), d.country().name(), null))
                    .forEach(merged::add);
        }
        if (scope != PlaceSearch.Scope.HOTELS_ONLY) {
            cache.cities().stream()
                    .filter(CityView.Detail::active)
                    .filter(d -> countryActive(d.country().id()))
                    .filter(d -> query.isEmpty()
                            || d.slug().toLowerCase(Locale.ROOT).contains(query) || nameMatches(d.name(), query))
                    .map(d -> new PlaceView(PlaceView.Kind.CITY, d.id(), d.slug(), d.name(), null,
                            null, d.id(), null, null, null, d.country().id(), d.country().name(), null))
                    .forEach(merged::add);
        }
        merged.sort(Comparator.comparing(PlaceView::slug, String.CASE_INSENSITIVE_ORDER));
        return merged.size() > max ? List.copyOf(merged.subList(0, max)) : merged;
    }

    private boolean countryActive(UUID countryId) {
        CountryView.Detail country = cache.countriesById().get(countryId);
        return country != null && country.active();
    }

    private static boolean ancestryActive(LocationView.Detail d,
            java.util.Map<UUID, AreaView.Detail> areasById,
            java.util.Map<UUID, CityView.Detail> citiesById,
            java.util.Map<UUID, CountryView.Detail> countriesById) {
        if (d.city() == null || d.country() == null) {
            return false;
        }
        if (d.area() != null) {
            AreaView.Detail area = areasById.get(d.area().id());
            if (area == null || !area.active()) {
                return false;
            }
        }
        CityView.Detail city = citiesById.get(d.city().id());
        CountryView.Detail country = countriesById.get(d.country().id());
        return city != null && city.active() && country != null && country.active();
    }

    private static String normalize(String query) {
        return query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean nameMatches(com.example.demo.shared.domain.i18n.Translated<String> name, String query) {
        return name.raw().values().stream().anyMatch(v -> v != null && v.toLowerCase(Locale.ROOT).contains(query));
    }

    private static int normPage(int page) {
        return Math.max(0, page);
    }

    private static int normSize(int size) {
        return PageClamp.size(size);
    }

    private static <T> Comparator<T> direction(Comparator<T> base, boolean desc) {
        return desc ? base.reversed() : base;
    }

    private static <T> Counts countsOf(List<T> all, Predicate<T> active) {
        return Counts.of(all.size(), all.stream().filter(active).count());
    }

    private static <T> Counts countsOf(List<T> all, Predicate<T> parent, Predicate<T> active) {
        List<T> inParent = all.stream().filter(parent).toList();
        return Counts.of(inParent.size(), inParent.stream().filter(active).count());
    }

    /**
     * Filter/sort happens on the full {@code Detail} list; the page slice is emitted as {@code Detail}s when
     * {@code detailed}, else mapped to {@code Summary}s. {@code S} (Detail) is a subtype of the sealed view
     * {@code V}, so details pass through unchanged.
     */
    private static <V, S extends V> Page<V> page(List<S> matched, boolean detailed,
                                                 Function<? super S, ? extends V> summariser,
                                                 int rawPage, int rawSize) {
        int page = normPage(rawPage);
        int size = normSize(rawSize);
        int from = Math.min(page * size, matched.size());
        int to = Math.min(from + size, matched.size());
        List<V> items = matched.subList(from, to).stream()
                .<V>map(s -> detailed ? s : summariser.apply(s))
                .toList();
        return new Page<>(items, page, size, matched.size());
    }
}
