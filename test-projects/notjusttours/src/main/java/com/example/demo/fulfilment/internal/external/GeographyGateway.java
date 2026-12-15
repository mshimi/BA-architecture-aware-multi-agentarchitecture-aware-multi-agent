package com.example.demo.fulfilment.internal.external;

import com.example.demo.geography.CityView;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code geography} module — the single place fulfilment resolves a city's
 * translated name + parent country name (frozen into the {@code ExcursionSnapshot} when a booking is minted).
 * Wraps {@link GeographyQueries}, confining {@code CityView}, and maps to the fulfilment-owned {@link CityInfo}.
 */
@Component("fulfilmentGeographyGateway")
public class GeographyGateway {

    private final GeographyQueries geography;

    public GeographyGateway(GeographyQueries geography) {
        this.geography = geography;
    }

    /** A city's translated name and its parent country's name, if the city exists. */
    public Optional<CityInfo> city(UUID cityId) {
        return geography.city(cityId).map(GeographyGateway::toCity);
    }

    private static CityInfo toCity(CityView.Detail city) {
        return new CityInfo(city.name(), city.country() == null ? null : city.country().name());
    }

    /** The fulfilment module's own view of a city: its translated {@code name} and parent {@code countryName}. */
    public record CityInfo(Translated<String> name, Translated<String> countryName) {
    }
}
