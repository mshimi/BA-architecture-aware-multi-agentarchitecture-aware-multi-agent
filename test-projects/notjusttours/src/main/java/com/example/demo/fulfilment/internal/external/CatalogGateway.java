package com.example.demo.fulfilment.internal.external;

import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.catalog.ExcursionSnapshotQueries;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionSnapshot;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code catalog} module — the single place fulfilment reads an excursion's
 * live display state, to freeze it onto a newly minted booking. Wraps {@link ExcursionSnapshotQueries} and maps
 * the port record into {@link SnapshotData}, re-typing the catalog enums into the fulfilment-owned
 * {@link ExcursionSnapshot} / {@link BookingFields} nested types — so no catalog type leaks past this gateway.
 * Geography stays a raw {@code cityId} here; the assembler hydrates the frozen city / country names via the
 * {@link GeographyGateway}.
 */
@Component("fulfilmentCatalogGateway")
public class CatalogGateway {

    private final ExcursionSnapshotQueries snapshots;

    public CatalogGateway(ExcursionSnapshotQueries snapshots) {
        this.snapshots = snapshots;
    }

    /** The live display state for {@code excursionId}, or empty when the excursion is not currently live. */
    public Optional<SnapshotData> liveSnapshot(UUID excursionId) {
        return snapshots.liveSnapshot(excursionId).map(CatalogGateway::toData);
    }

    private static SnapshotData toData(ExcursionSnapshotQueries.LiveExcursionSnapshot s) {
        return new SnapshotData(
                s.title(),
                toKind(s.type()),
                s.shortDescription(),
                s.itinerary().stream()
                        .map(step -> new ExcursionSnapshot.ItineraryStep(step.title(), step.description()))
                        .toList(),
                s.meetingPointDescription(),
                s.meetingPointAddress(),
                s.coverImageId(),
                s.durationMinutes(),
                s.cityId(),
                toAmendment(s.bookingFieldAmendment()),
                toPickupRequirement(s.pickupRequirement()));
    }

    private static ExcursionSnapshot.Kind toKind(ExcursionCardQueries.ExcursionType type) {
        return type == ExcursionCardQueries.ExcursionType.PRIVATE
                ? ExcursionSnapshot.Kind.PRIVATE
                : ExcursionSnapshot.Kind.SHARED;
    }

    /**
     * The catalog rule as the snapshot's record of what was shown — the governing copy on the booking is the
     * one frozen into {@code BookingFields} off the cart line, never this.
     */
    private static BookingFields.AmendmentRule toAmendment(ExcursionSnapshotQueries.BookingFieldAmendment rule) {
        return rule == null || rule.policy() == null ? null
                : BookingFields.AmendmentRule.of(
                        BookingFields.AmendmentRule.Policy.valueOf(rule.policy().name()),
                        rule.hoursBeforeStart());
    }

    /** The fulfilment-owned slice of the live display state — exactly the {@link ExcursionSnapshot} fields. */
    /**
     * The catalog's published mirror, as fulfilment's own frozen copy.
     *
     * <p>A missing one freezes as {@code UNAVAILABLE} — the only value that cannot mislead a booking already
     * made. Guessing {@code OPTIONAL} would let a pickup be dropped from an excursion that requires it;
     * guessing {@code REQUIRED} would refuse to drop one that was never offered.
     */
    private static ExcursionSnapshot.PickupRequirement toPickupRequirement(
            ExcursionSnapshotQueries.PickupRequirement published) {
        return published == null ? ExcursionSnapshot.PickupRequirement.UNAVAILABLE
                : ExcursionSnapshot.PickupRequirement.valueOf(published.name());
    }

    public record SnapshotData(
            Translated<String> title,
            ExcursionSnapshot.Kind kind,
            Translated<String> shortDescription,
            List<ExcursionSnapshot.ItineraryStep> itinerary,
            Translated<String> meetingPointDescription,
            String meetingPointAddress,
            UUID coverImageId,
            Integer durationMinutes,
            UUID cityId,
            BookingFields.AmendmentRule amendmentRule,

            /** Whether the pickup can be gone without — frozen onto the trip and read long afterwards. */
            ExcursionSnapshot.PickupRequirement pickupRequirement) {
    }
}
