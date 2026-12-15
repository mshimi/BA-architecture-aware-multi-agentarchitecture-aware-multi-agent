package com.example.demo.geography;

import com.example.demo.shared.Page;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The single read API for the whole {@code geography} module (one queries reader per module). Lists,
 * by-parent reads and search return lightweight {@code Summary} views; single-item reads come in two
 * shapes — {@code …Summary(id)} and {@code …(id)} (the full {@code Detail}, which nests the parent
 * ancestry as summaries). An implementation lives under {@code internal/queries}.
 */
public interface GeographyQueries {

    List<CountryView.Summary> countries();

    List<CountryView.Summary> activeCountries();

    /**
     * Flexible admin list: filter (active + text), sort, and paginate countries. When {@code detailed}
     * the page items are {@code Detail}s (parent ancestry nested); otherwise lightweight {@code Summary}s.
     */
    Page<CountryView> searchCountries(GeographySearch.Country criteria, boolean detailed);

    Optional<CountryView.Summary> countrySummary(UUID id);

    Optional<CountryView.Detail> country(UUID id);

    Optional<CountryView.Summary> countryBySlug(String slug);

    List<CityView.Summary> cities();

    /**
     * Flexible admin list: filter (active + text + country by id or slug), sort, and paginate cities.
     * When {@code detailed} the items are {@code Detail}s (country nested); otherwise {@code Summary}s.
     */
    Page<CityView> searchCities(GeographySearch.City criteria, boolean detailed);

    List<CityView.Summary> citiesByCountry(UUID countryId);

    List<CityView.Summary> activeCitiesByCountry(UUID countryId);

    Optional<CityView.Summary> citySummary(UUID id);

    Optional<CityView.Detail> city(UUID id);

    List<AreaView.Summary> areas();

    /**
     * Flexible admin list: filter (active + text + city by id or slug), sort, and paginate areas.
     * When {@code detailed} the items are {@code Detail}s (city + country nested); otherwise {@code Summary}s.
     */
    Page<AreaView> searchAreas(GeographySearch.Area criteria, boolean detailed);

    List<AreaView.Summary> areasByCity(UUID cityId);

    List<AreaView.Summary> activeAreasByCity(UUID cityId);

    Optional<AreaView.Summary> areaSummary(UUID id);

    Optional<AreaView.Detail> area(UUID id);

    List<LocationView.Summary> locations();

    /**
     * Flexible admin list: filter (active + text + area by id or slug + type), sort, and paginate locations.
     * When {@code detailed} the items are {@code Detail}s (area + city + country nested); otherwise {@code Summary}s.
     */
    Page<LocationView> searchLocations(GeographySearch.Location criteria, boolean detailed);

    List<LocationView.Summary> locationsByArea(UUID areaId);

    List<LocationView.Summary> activeLocationsByArea(UUID areaId);

    Optional<LocationView.Summary> locationSummary(UUID id);

    Optional<LocationView.Detail> location(UUID id);

    /**
     * A merged, searchable list of hotels (locations) and cities for a storefront place picker — included per the
     * {@link PlaceSearch#scope() scope}, the location side narrowed by {@link PlaceSearch#locationTypes() location
     * types}, name / slug searched, limited to active places, and capped at {@code limit} rows (the query filters
     * and limits in the database via a {@code UNION}).
     */
    List<PlaceView> searchPlaces(PlaceSearch criteria, int limit);

    List<SiteView.Summary> sites();

    List<SiteView.Summary> sitesByCountry(UUID countryId);

    List<SiteView.Summary> activeSitesByCountry(UUID countryId);

    Optional<SiteView.Summary> siteSummary(UUID id);

    Optional<SiteView.Detail> site(UUID id);

    /**
     * Flexible admin list: filter (active + text + country by id/slug + sea + activity), sort, paginate.
     * When {@code detailed} the items are {@code Detail}s (country nested); otherwise {@code Summary}s.
     */
    Page<SiteView> searchSites(GeographySearch.Site criteria, boolean detailed);

    // ── Dashboard stats (aggregate counts per level) ──────────────────────────────────────────────────

    /** Country counts (total/active/inactive); when {@code countryId} is given, also that country's cities. */
    CountryStats countryStats(UUID countryId);

    /** City counts; when {@code cityId} is given, also that city's areas. */
    CityStats cityStats(UUID cityId);

    /** Area counts; when {@code areaId} is given, also that area's locations. */
    AreaStats areaStats(UUID areaId);

    /** Location counts — for the whole catalog, or (when {@code areaId} is given) scoped to that area. */
    LocationStats locationStats(UUID areaId);

    /** Site counts — for the whole catalog, or (when {@code countryId} is given) scoped to that country. */
    SiteStats siteStats(UUID countryId);
}
