package com.example.demo.geography.internal.external;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.GeographyException;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.LocationView;
import com.example.demo.geography.PlaceLookupUseCase;
import com.example.demo.geography.PlaceSearch;
import com.example.demo.geography.PlaceView;
import com.example.demo.geography.internal.domain.location.Location;
import com.example.demo.geography.internal.domain.location.LocationRepository;
import com.example.demo.geography.internal.external.GooglePlacesClient.PlaceDetails;
import com.example.demo.geography.internal.external.GooglePlacesClient.Suggestion;
import com.example.demo.geography.internal.queries.PlaceLookupSupport;
import com.example.demo.language.Language;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Slugs;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orchestrates the Google-backed place lookup (see {@link PlaceLookupUseCase} for the contract).
 * The order of the gates in {@link #search} is deliberate: everything free and local is decided
 * before the quota is spent, and the quota is spent before the network is touched — a denied client
 * costs Google nothing and sees a perfectly normal catalog answer.
 */
@UseCase
class PlaceLookupHandler implements PlaceLookupUseCase {

    /** Below this many typed characters the fallback would only return noise. */
    private static final int MIN_QUERY_LENGTH = 3;

    private final GeographyQueries queries;
    private final GooglePlacesClient google;
    private final PlacesQuotaGuard quota;
    private final PlacesProperties properties;
    private final PlaceLookupSupport support;
    private final LocationRepository locations;

    PlaceLookupHandler(GeographyQueries queries, GooglePlacesClient google, PlacesQuotaGuard quota,
            PlacesProperties properties, PlaceLookupSupport support, LocationRepository locations) {
        this.queries = queries;
        this.google = google;
        this.quota = quota;
        this.properties = properties;
        this.support = support;
        this.locations = locations;
    }

    @Override
    public List<PlaceView> search(PlaceSearch criteria, int limit, String clientKey) {
        List<PlaceView> catalog = queries.searchPlaces(criteria, limit);
        if (criteria.scope() == PlaceSearch.Scope.CITIES_ONLY || !meaningfulQuery(criteria.query())) {
            return catalog;
        }
        long catalogLocations = catalog.stream().filter(p -> p.kind() == PlaceView.Kind.LOCATION).count();
        if (catalogLocations >= properties.minDbResults() || !google.configured()) {
            return catalog;
        }
        Optional<PlaceBounds> bounds = support.bounds();
        if (bounds.isEmpty() || !quota.tryAcquire(clientKey)) {
            return catalog; // no drawn ground, or the budget says no — the catalog answer IS the answer
        }
        List<Suggestion> suggestions = google.autocomplete(criteria.query().strip(), bounds.get());
        if (suggestions.isEmpty()) {
            return catalog;
        }
        List<PlaceView> merged = new ArrayList<>(catalog);
        java.util.Set<LocationType> wanted = criteria.locationTypes();
        java.util.Set<String> catalogNames = catalog.stream()
                .filter(p -> p.kind() == PlaceView.Kind.LOCATION && p.enName() != null)
                .map(p -> normalizedName(p.enName()))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        for (Suggestion suggestion : suggestions) {
            quota.remember(suggestion); // select() needs the clicked name — details cannot return one
            LocationType type = GooglePlaceTypes.toLocationType(suggestion.types());
            if (wanted != null && !wanted.isEmpty() && !wanted.contains(type)) {
                continue; // the caller's type filter binds SUGGESTIONS too — a mall must not
                          // slip into a hotels-only picker just because Google knows it
            }
            if (catalogNames.contains(normalizedName(suggestion.mainText()))) {
                continue; // a hand-made catalog row with the same name is already on screen —
                          // offering Google's copy of it beside ours would read as a duplicate
            }
            if (locations.findByGooglePlaceId(suggestion.placeId()).isPresent()) {
                continue; // already adopted — if it matched the query it is among the catalog rows
            }
            merged.add(new PlaceView(PlaceView.Kind.LOCATION, null, null, null, suggestion.mainText(),
                    type, null, null, null, null, null, null, suggestion.placeId()));
        }
        return merged;
    }

    @Override
    @Transactional
    public PlaceView select(Select command) {
        String ref = command.ref().strip();
        Optional<Location> existing = locations.findByGooglePlaceId(ref);
        if (existing.isPresent()) {
            // committed earlier, so the cached read side knows it — full resolved ancestry included
            return queries.location(existing.get().id()).map(PlaceLookupHandler::toPlace)
                    .orElseGet(() -> assembled(existing.get()));
        }
        if (!google.configured() || !quota.tryAcquire(command.clientKey())) {
            throw new GeographyException.PlaceRefUnknown(ref);
        }
        PlaceDetails details = google.details(ref)
                .orElseThrow(() -> new GeographyException.PlaceRefUnknown(ref));
        Optional<Suggestion> remembered = quota.recall(ref);
        String name = remembered.map(Suggestion::mainText).map(String::strip).filter(s -> !s.isEmpty())
                .orElseGet(() -> sanitize(command.name()));
        if (name == null) {
            throw new GeographyException.PlaceRefUnknown(ref); // no remembered name, no fallback — nothing to call it
        }
        // CONVERGENCE: a hand-made row with the same name and no Google identity yet is (almost
        // certainly) the same place — attach the id to it instead of spawning a duplicate. A row
        // whose own pin sits far away is a genuine namesake and is left alone.
        Optional<Location> handMade = locations.findByEnNameIgnoreCaseAndGooglePlaceIdIsNull(name).stream()
                .filter(l -> nearEnough(l, details))
                .findFirst();
        if (handMade.isPresent()) {
            Location location = handMade.get();
            location.linkGooglePlace(details.placeId(), details.latitude(), details.longitude(),
                    details.formattedAddress());
            locations.save(location);
            return assembled(location);
        }
        List<String> types = !details.types().isEmpty()
                ? details.types()
                : remembered.map(Suggestion::types).orElse(List.of());
        Location location = Location.addFromPlace(details.placeId(), name,
                GooglePlaceTypes.toLocationType(types), dedupedSlug(name),
                details.latitude(), details.longitude(), details.formattedAddress());
        locations.save(location);
        return assembled(location);
    }

    /** ~2 km in degrees — same-name rows farther apart than this are namesakes, not the same place. */
    private static final double LINK_TOLERANCE_DEG = 0.02;

    private static boolean nearEnough(Location existing, PlaceDetails details) {
        Double lat = existing.latitude();
        Double lng = existing.longitude();
        if (lat == null || lng == null) {
            return true; // a pin-less hand-made row has nothing to contradict the match
        }
        return Math.abs(lat - details.latitude()) <= LINK_TOLERANCE_DEG
                && Math.abs(lng - details.longitude()) <= LINK_TOLERANCE_DEG;
    }

    private static String normalizedName(String name) {
        return name == null ? "" : name.strip().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean meaningfulQuery(@Nullable String query) {
        return query != null && query.strip().length() >= MIN_QUERY_LENGTH;
    }

    /** Adopted places have no area, so their slugs dedupe app-wide: {@code slug}, {@code slug-2}, … */
    private String dedupedSlug(String name) {
        String base = Slugs.from(name);
        String slug = base;
        int n = 2;
        while (locations.existsBySlug(slug)) {
            slug = base + "-" + n++;
        }
        return slug;
    }

    private static @Nullable String sanitize(@Nullable String name) {
        if (name == null) {
            return null;
        }
        String stripped = name.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    private static PlaceView toPlace(LocationView.Detail d) {
        return new PlaceView(PlaceView.Kind.LOCATION, d.id(), d.slug(), d.name(), d.enName(), d.type(),
                d.city() == null ? null : d.city().id(), d.city() == null ? null : d.city().name(),
                d.area() == null ? null : d.area().id(),
                d.area() == null ? null : d.area().name(),
                d.country() == null ? null : d.country().id(),
                d.country() == null ? null : d.country().name(), null);
    }

    /**
     * The view of a location adopted IN THIS transaction — the cached read side cannot see it yet
     * (eviction is AFTER_COMMIT), so the ancestry is resolved point-in-polygon right here. An adopted
     * place carries the same name in every language, so rebuilding the map from {@code enName} is exact.
     */
    private PlaceView assembled(Location location) {
        AreaView.Detail area = null;
        CityView.Detail city = null;
        Double lat = location.latitude();
        Double lng = location.longitude();
        if (lat != null && lng != null) {
            area = support.resolveArea(lat, lng);
            if (area == null) {
                city = support.resolveCity(lat, lng);
            }
        }
        CityView.Summary citySummary = area != null ? area.city() : null;
        return new PlaceView(PlaceView.Kind.LOCATION, location.id(), location.slug(),
                allLanguages(location.enName()), location.enName(), location.type(),
                citySummary != null ? citySummary.id() : city != null ? city.id() : null,
                citySummary != null ? citySummary.name() : city != null ? city.name() : null,
                area == null ? null : area.id(),
                area == null ? null : area.name(),
                area != null ? area.country().id() : city != null ? city.country().id() : null,
                area != null ? area.country().name() : city != null ? city.country().name() : null,
                null);
    }

    private static Translated<String> allLanguages(String value) {
        Map<Language, String> all = new EnumMap<>(Language.class);
        for (Language language : Language.values()) {
            all.put(language, value);
        }
        return new Translated<>(all);
    }
}
