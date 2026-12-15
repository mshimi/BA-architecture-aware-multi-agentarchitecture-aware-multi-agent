package com.example.demo.cart.internal.external;

import com.example.demo.geography.CityView;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.LocationView;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code geography} module — the single place the booking module reads geography:
 * the chosen pickup place (a location / hotel, with its parent area) and a city's translated name + parent country
 * name. Wraps {@link GeographyQueries}, confining {@code LocationView} / {@code CityView} / {@code CountryView}, and
 * maps to the booking-owned {@link PickupInfo} / {@link CityInfo}.
 */
@Component("cartGeographyGateway")
public class GeographyGateway {

    private final GeographyQueries geography;

    GeographyGateway(GeographyQueries geography) {
        this.geography = geography;
    }

    /** The chosen pickup place — its id, slug, name, parent area and {@link LocationType type} — if it exists. */
    public Optional<PickupInfo> pickup(UUID locationId) {
        return geography.locationSummary(locationId)
                .map(location -> new PickupInfo(location.id(), location.slug(), location.name(), location.areaId(),
                        location.type()));
    }

    /** A city's translated name and its parent country's name, if the city exists. */
    public Optional<CityInfo> city(UUID cityId) {
        return geography.city(cityId).map(GeographyGateway::toCity);
    }

    private static CityInfo toCity(CityView.Detail city) {
        return new CityInfo(city.name(), city.country() == null ? null : city.country().name());
    }

    /** The booking module's own view of a pickup place: id, slug, translated name, parent {@code areaId} and {@code type}. */
    public record PickupInfo(UUID id, String slug, Translated<String> name, UUID areaId, LocationType type) {
    }

    /** The booking module's own view of a city: its translated {@code name} and parent {@code countryName}. */
    public record CityInfo(Translated<String> name, Translated<String> countryName) {
    }
}
