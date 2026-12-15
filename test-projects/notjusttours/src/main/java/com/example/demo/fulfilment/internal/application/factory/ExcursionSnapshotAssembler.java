package com.example.demo.fulfilment.internal.application.factory;

import com.example.demo.fulfilment.internal.domain.excursion.ExcursionSnapshot;
import com.example.demo.fulfilment.internal.external.CatalogGateway;
import com.example.demo.fulfilment.internal.external.GeographyGateway;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Composes the display snapshot frozen onto a newly minted excursion booking: the catalog's live display state
 * ({@link CatalogGateway}) plus the resolved city / country names ({@link GeographyGateway}), stamped with the
 * freeze moment. Empty when the excursion is not currently live — the booking is still minted, just without a
 * snapshot, and reads degrade exactly as they did before this pass existed. A city that no longer resolves
 * leaves the name fields null while keeping the raw {@code cityId}.
 *
 * <p>Public because the customer read path composes the same snapshot as a read-time stand-in for bookings
 * minted before this pass existed (their frozen copy is forever null) — see {@code CustomerBookingMapper}.
 */
@Component("fulfilmentExcursionSnapshotAssembler")
public class ExcursionSnapshotAssembler {

    private final CatalogGateway catalog;
    private final GeographyGateway geography;

    public ExcursionSnapshotAssembler(CatalogGateway catalog, GeographyGateway geography) {
        this.catalog = catalog;
        this.geography = geography;
    }

    /** The snapshot to freeze for {@code excursionId} at {@code frozenAt}, or empty when it is not live. */
    public Optional<ExcursionSnapshot> assemble(UUID excursionId, Instant frozenAt) {
        if (excursionId == null) {
            return Optional.empty();
        }
        return catalog.liveSnapshot(excursionId).map(data -> toSnapshot(data, frozenAt));
    }

    private ExcursionSnapshot toSnapshot(CatalogGateway.SnapshotData data, Instant frozenAt) {
        Optional<GeographyGateway.CityInfo> city = data.cityId() == null
                ? Optional.empty()
                : geography.city(data.cityId());
        return ExcursionSnapshot.builder()
                .title(data.title())
                .kind(data.kind())
                .shortDescription(data.shortDescription())
                .itinerary(data.itinerary())
                .pickupRequirement(data.pickupRequirement())
                .meetingPointDescription(data.meetingPointDescription())
                .meetingPointAddress(data.meetingPointAddress())
                .coverImageId(data.coverImageId())
                .durationMinutes(data.durationMinutes())
                .cityId(data.cityId())
                .cityName(city.map(GeographyGateway.CityInfo::name).orElse(null))
                .countryName(city.map(GeographyGateway.CityInfo::countryName).orElse(null))
                .amendmentRule(data.amendmentRule())
                .frozenAt(frozenAt)
                .build();
    }

}
