package com.example.demo.geography.internal.queries;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.internal.external.PlaceBounds;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * The read-side services the place lookup needs, bridged out of this package ({@code
 * GeographyDetailCache} is deliberately package-private): the cached autocomplete restriction
 * rectangle, and point-in-polygon ancestry resolution for a freshly adopted place (whose row is not
 * in the cached location list yet — same transaction, eviction is AFTER_COMMIT).
 */
@Component
public class PlaceLookupSupport {

    private final GeographyDetailCache cache;

    PlaceLookupSupport(GeographyDetailCache cache) {
        this.cache = cache;
    }

    public Optional<PlaceBounds> bounds() {
        return cache.placesBounds();
    }

    public AreaView.@Nullable Detail resolveArea(double latitude, double longitude) {
        return LocationAncestry.area(latitude, longitude, null, cache.areas());
    }

    public CityView.@Nullable Detail resolveCity(double latitude, double longitude) {
        return LocationAncestry.city(latitude, longitude, cache.cities());
    }
}
