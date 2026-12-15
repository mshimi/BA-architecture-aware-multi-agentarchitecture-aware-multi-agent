package com.example.demo.catalog.internal.web;

import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.queries.inputs.LocationContext;
import com.example.demo.shared.web.AccommodationSelection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;

/**
 * Resolves the visitor's {@link AccommodationSelection} (from the {@code ACC} cookie) into a {@link LocationContext}
 * for relevance ranking, walking the {@code geography} module's read port up the hierarchy:
 *
 * <ul>
 *   <li>a <strong>hotel</strong> → its {@code area} → {@code city} → {@code country};</li>
 *   <li>a <strong>city</strong> → itself → {@code country} (no specific pickup area).</li>
 * </ul>
 *
 * <p>The "nearby" tier is, for now, the other active cities in the same country — a coarse placeholder; a curated
 * adjacency or real distance is the upgrade. Returns {@code null} when there is no selection or it no longer
 * resolves, so the query treats it as "no personalization".
 */
@Component
public class AccommodationContextResolver {

    private final GeographyGateway geography;

    AccommodationContextResolver(GeographyGateway geography) {
        this.geography = geography;
    }

    /** The visitor's location context, or {@code null} when there is no (resolvable) accommodation. */
    @Nullable
    public LocationContext resolve(@Nullable AccommodationSelection accommodation) {
        if (accommodation == null) {
            return null;
        }
        return switch (accommodation.type()) {
            case HOTEL -> fromHotel(accommodation.id());
            case CITY -> fromCity(accommodation.id());
        };
    }

    private LocationContext fromHotel(UUID locationId) {
        UUID areaId = geography.areaOfLocation(locationId).orElse(null);
        if (areaId == null) {
            return null; // the hotel no longer resolves
        }
        UUID cityId = geography.areaSummary(areaId).map(GeographyGateway.AreaInfo::cityId).orElse(null);
        return new LocationContext(areaId, cityId, nearbyCities(cityId));
    }

    private LocationContext fromCity(UUID cityId) {
        if (geography.citySummary(cityId).isEmpty()) {
            return null; // the city no longer resolves
        }
        return new LocationContext(null, cityId, nearbyCities(cityId));
    }

    /** Placeholder "near": the other active cities in the same country as {@code cityId}. */
    private Set<UUID> nearbyCities(@Nullable UUID cityId) {
        if (cityId == null) {
            return Set.of();
        }
        UUID countryId = geography.citySummary(cityId).map(GeographyGateway.CityInfo::countryId).orElse(null);
        if (countryId == null) {
            return Set.of();
        }
        return geography.activeCitiesByCountry(countryId).stream()
                .map(GeographyGateway.CityInfo::id)
                .filter(id -> !id.equals(cityId))
                .collect(Collectors.toSet());
    }
}
