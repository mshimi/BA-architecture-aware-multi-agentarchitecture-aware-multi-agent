package com.example.demo.transfers.internal.infrastructure.external;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.CountryView;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.LocationView;
import com.example.demo.language.Language;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code geography} module — the single place the transfers module reads area
 * data and resolves a location / place to its full ancestry (area → city → country). Wraps
 * {@link GeographyQueries}, resolves the (translated) city / country names in {@link Language#ENGLISH} (matching
 * the module's English-only labels), and maps to the transfers-owned {@link AreaInfo} / {@link PlaceInfo}.
 */
@Component
public class GeographyGateway {

    private final GeographyQueries geography;

    GeographyGateway(GeographyQueries geography) {
        this.geography = geography;
    }

    /** The area — its name, parent-city name and whether it is active — if it exists. */
    public Optional<AreaInfo> area(UUID id) {
        return geography.area(id).map(GeographyGateway::toInfo);
    }

    /** A place (hotel/location) with its full ancestry — id + name, and its area / city / country — if it exists. */
    public Optional<PlaceInfo> place(UUID locationId) {
        return geography.location(locationId).map(GeographyGateway::toPlaceInfo);
    }

    private static AreaInfo toInfo(AreaView.Detail area) {
        String city = area.city() != null ? area.city().name(Language.ENGLISH) : null;
        String zoneId = area.city() != null ? area.city().zoneId() : null;
        return new AreaInfo(area.id(), area.name(), city, zoneId, area.active());
    }

    private static PlaceInfo toPlaceInfo(LocationView.Detail location) {
        AreaView.Summary area = location.area();
        CityView.Summary city = location.city();
        CountryView.Summary country = location.country();
        return new PlaceInfo(
                location.id(), location.name(Language.ENGLISH),
                area != null ? area.id() : null, area != null ? area.name() : null,
                city != null ? city.id() : null, city != null ? city.name(Language.ENGLISH) : null,
                country != null ? country.id() : null,
                country != null ? country.isoCode() : null,
                country != null ? country.name(Language.ENGLISH) : null);
    }

    /**
     * The transfers module's own view of an area: id, name, parent-city name, the city's IANA {@code zoneId} and
     * the active flag.
     *
     * <p>The zone is here because a transfer's booking window and release cutoff are measured against local pickup
     * time, and "local" means the area's city — so the projection freezes it at recompute rather than the hot quote
     * path looking it up per request.
     */
    public record AreaInfo(UUID id, String name, String city, String zoneId, boolean active) {
    }

    /**
     * The transfers module's own view of a place (hotel/location) with its geography ancestry: the place id +
     * name, plus the id and name of its area, city and country.
     */
    public record PlaceInfo(UUID id, String name,
                            UUID areaId, String areaName,
                            UUID cityId, String cityName,
                            UUID countryId, String countryIso, String countryName) {
    }
}
