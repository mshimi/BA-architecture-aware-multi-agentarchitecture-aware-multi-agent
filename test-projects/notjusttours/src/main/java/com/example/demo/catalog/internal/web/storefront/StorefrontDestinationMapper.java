package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.queries.views.DestinationCount;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Enriches the catalog's raw {@link DestinationCount} aggregates (city id + live-excursion count) into storefront
 * {@link StorefrontDestinationView} cards, resolving each city's name / country / cover image from the geography
 * module — the same boundary the storefront excursion mapper follows (catalog owns the excursion→city link, geography
 * owns the name). Cities that no longer resolve, or are inactive, are dropped: the homepage shows only live, visible
 * destinations.
 *
 * <p>Geography exposes no batch-by-ids read and the cover image lives only on the {@code CityView.Detail} read, so
 * this resolves one {@code geo.city(id)} per destination — fine for the small, capped homepage list, and geography's
 * reads are cached.
 */
@Component
class StorefrontDestinationMapper {

    private final GeographyGateway geo;

    StorefrontDestinationMapper(GeographyGateway geo) {
        this.geo = geo;
    }

    List<StorefrontDestinationView> destinations(List<DestinationCount> counts) {
        return counts.stream()
                .map(this::toView)
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<StorefrontDestinationView> toView(DestinationCount count) {
        return geo.city(count.cityId())
                .filter(GeographyGateway.CityDetailInfo::active)
                .map(city -> new StorefrontDestinationView(
                        city.id(),
                        city.slug(),
                        city.name(),
                        city.countryId(),
                        city.countryName(),
                        city.coverImageId(),
                        count.excursionCount()));
    }
}
