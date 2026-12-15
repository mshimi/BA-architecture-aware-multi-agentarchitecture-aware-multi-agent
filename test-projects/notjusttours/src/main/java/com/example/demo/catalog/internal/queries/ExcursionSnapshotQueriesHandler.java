package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.ExcursionCardQueries;
import com.example.demo.catalog.ExcursionSnapshotQueries;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.catalog.internal.queries.views.LiveExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The catalog-internal implementation of the public {@link ExcursionSnapshotQueries} port. Like
 * {@link CachingExcursionCardQueries} it delegates to {@link LiveExcursionQueries#getByExcursionId} (the
 * {@code live_excursions ⋈ excursions} projection, filtered to the live row), but maps the <em>whole</em>
 * {@link ExcursionRow} + {@link LiveExcursionRow} pair up into the port's snapshot instead of down to a card.
 * Category / tag names resolve through the {@link ExcursionRefGateway} name lists; ids that no longer resolve are
 * dropped (a frozen name list has nothing to render for an id).
 *
 * <p><strong>Not cached</strong> on purpose: the read happens once per booking at creation time, and the card
 * cache's eviction listener would not cover a snapshot this wide — caching it would risk freezing stale content.
 */
@Component
class ExcursionSnapshotQueriesHandler implements ExcursionSnapshotQueries {

    private final LiveExcursionQueries live;
    private final ExcursionRefGateway refs;

    ExcursionSnapshotQueriesHandler(LiveExcursionQueries live, ExcursionRefGateway refs) {
        this.live = live;
        this.refs = refs;
    }

    @Override
    public Optional<LiveExcursionSnapshot> liveSnapshot(UUID excursionId) {
        return live.getByExcursionId(excursionId).map(detail -> toSnapshot(detail.excursion(), detail.live()));
    }

    private LiveExcursionSnapshot toSnapshot(ExcursionRow e, LiveExcursionRow l) {
        return new LiveExcursionSnapshot(
                e.id(), e.slug(), e.title(), mapType(e.type()), e.coverImageId(), e.imageIds(), e.videoIds(),
                e.shortDescription(), e.longDescription(), e.highlights(),
                e.itinerary().stream().map(s -> new ItineraryStep(s.title(), s.description())).toList(),
                e.meetingPointDescription(), e.meetingPointAddress(),
                e.durationMinutes(), e.childrenAllowed(), e.minAge(),
                e.cityId(), categoryNames(e.categoryIds()), tagNames(e.tagIds()),
                amendment(e.bookingFieldAmendment()),
                pickupRequirement(e.transferRequirement()),
                liveBlock(l));
    }

    /**
     * The pickup requirement, as the published mirror.
     *
     * <p>A missing one reads as {@code UNAVAILABLE} rather than {@code OPTIONAL}: it is the only value that
     * cannot mislead a booking already made. Guessing {@code OPTIONAL} would let a pickup be dropped from an
     * excursion that requires it; guessing {@code REQUIRED} would refuse to drop one that was never offered.
     */
    private static PickupRequirement pickupRequirement(
            com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement requirement) {
        return requirement == null ? PickupRequirement.UNAVAILABLE
                : PickupRequirement.valueOf(requirement.name());
    }

    /** The amendment rule; a row that predates it reads as the platform default, per {@code ExcursionRow}. */
    private static BookingFieldAmendment amendment(ExcursionRow.BookingFieldAmendment rule) {
        if (rule == null) {
            return new BookingFieldAmendment(AmendmentPolicy.ALLOWED,
                    com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment
                            .DEFAULT_HOURS_BEFORE_START);
        }
        return new BookingFieldAmendment(AmendmentPolicy.valueOf(rule.policy().name()), rule.hoursBeforeStart());
    }

    private List<Translated<String>> categoryNames(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.CategoryInfo> byId = refs.categories().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.CategoryInfo::id, Function.identity()));
        return ids.stream()
                .map(byId::get)
                .filter(c -> c != null && c.name() != null)
                .map(ExcursionRefGateway.CategoryInfo::name)
                .toList();
    }

    /**
     * Deliberately still {@code List<String>} (English), although tag names are translated now: the snapshot is
     * frozen as JSON onto every existing fulfilment {@code Trip}, and widening this field would make those stored
     * copies unreadable. The voucher shows English tags, exactly as it always has.
     */
    private List<String> tagNames(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, ExcursionRefGateway.TagInfo> byId = refs.tags().stream()
                .collect(Collectors.toMap(ExcursionRefGateway.TagInfo::id, Function.identity()));
        return ids.stream()
                .map(byId::get)
                .filter(t -> t != null && t.name() != null)
                .map(t -> t.name().getExact(Language.ENGLISH).orElse(null))
                .filter(name -> name != null && !name.isBlank())
                .toList();
    }

    private static Live liveBlock(LiveExcursionRow l) {
        return new Live(l.fromPriceCurrency(), l.fromPriceAmount(), l.fromPriceOfferAmount(),
                mapOfferKind(l.fromPriceOfferKind()), l.displayBookingCount(), l.displayReviewCount(),
                l.displayAverageRating(), l.liveAt());
    }

    private static OfferKind mapOfferKind(com.example.demo.catalog.internal.domain.commercials.offer.OfferKind kind) {
        return kind == null ? null : switch (kind) {
            case PERCENTAGE_DISCOUNT -> OfferKind.PERCENTAGE_DISCOUNT;
            case FIXED_PRICE -> OfferKind.FIXED_PRICE;
            case MINUS_PRICE -> OfferKind.MINUS_PRICE;
            case EARLY_BOOKING -> OfferKind.EARLY_BOOKING;
        };
    }

    private static ExcursionCardQueries.ExcursionType mapType(
            com.example.demo.catalog.internal.domain.excursion.ExcursionType type) {
        return switch (type) {
            case SHARED -> ExcursionCardQueries.ExcursionType.SHARED;
            case PRIVATE -> ExcursionCardQueries.ExcursionType.PRIVATE;
        };
    }
}
