package com.example.demo.catalog;

import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The {@code catalog} module's public port for the <strong>full display snapshot</strong> of a live excursion —
 * everything another module needs to freeze "what the customer saw when they booked" (the {@code booking} module
 * copies it onto the aggregate at confirmation). Where {@link ExcursionCardQueries} serves the small storefront
 * card for a cart line, this port serves the whole editorial content plus the live-projection block, in one read.
 *
 * <p>A snapshot is returned <strong>only when the excursion is currently live</strong> (published and sellable) —
 * an empty result means "not sellable right now", so a caller freezing at purchase time treats empty as
 * "no snapshot available" and degrades. There is deliberately no {@code state} field: by contract it would always
 * read LIVE.
 *
 * <p>Classification is resolved, not referenced: {@code categories} / {@code tags} carry the reference
 * <em>names</em> (ids would go stale in a frozen copy and render nothing). Geography is <em>not</em> resolved —
 * the snapshot carries the raw {@code cityId} and the caller hydrates city / country names via the
 * {@code geography} module, same as {@link ExcursionCardQueries}. Cancellation is omitted on purpose: a booking
 * freezes its own {@code CancellationSnapshot} off the priced cart line, and a second copy here would invite
 * divergence.
 */
public interface ExcursionSnapshotQueries {

    /** The full display snapshot for {@code excursionId}, or empty when the excursion is not currently live. */
    Optional<LiveExcursionSnapshot> liveSnapshot(UUID excursionId);

    /**
     * The full display state of a live excursion: identity ({@code excursionId} / {@code slug}), the editorial
     * content (title, descriptions, meeting point, highlights, itinerary, media), the display constraints
     * (duration, children rules), the resolved classification names, the raw {@code cityId}, and the
     * {@link Live} projection block. Per-language text stays {@link Translated} — the caller decides how (and
     * whether) to resolve languages.
     */
    record LiveExcursionSnapshot(
            UUID excursionId,
            String slug,
            Translated<String> title,
            ExcursionCardQueries.ExcursionType type,
            UUID coverImageId,
            List<UUID> imageIds,
            List<UUID> videoIds,
            Translated<String> shortDescription,
            Translated<String> longDescription,
            List<Translated<String>> highlights,
            List<ItineraryStep> itinerary,
            Translated<String> meetingPointDescription,
            String meetingPointAddress,
            Integer durationMinutes,
            boolean childrenAllowed,
            Integer minAge,
            UUID cityId,
            List<Translated<String>> categories,
            List<String> tags,
            /** Whether guests may amend their booking-field answers, and until how long before the start. */
            BookingFieldAmendment bookingFieldAmendment,

            /** Whether the hotel pickup is required, optional, or not offered at all. */
            PickupRequirement pickupRequirement,

            Live live) {
    }

    /**
     * The excursion's booking-field amendment rule: whether a guest may still change the answers they gave at
     * checkout, and the cut-off in hours before the trip starts. Always present — an excursion that never chose
     * one carries the platform default (allowed, 24 hours).
     */
    record BookingFieldAmendment(AmendmentPolicy policy, int hoursBeforeStart) {
    }

    /** Whether guests may change their booking-field answers after booking. */
    enum AmendmentPolicy {
        ALLOWED,
        DENIED
    }

    /**
     * Whether an excursion's hotel pickup can be gone without.
     *
     * <p>Mirrored here rather than exposing the catalog's own enum, exactly as {@link AmendmentPolicy} is: a
     * consumer must not have to import a type from {@code catalog.internal} to read a published snapshot.
     */
    enum PickupRequirement {

        /** The pickup is part of the excursion and cannot be dropped. */
        REQUIRED,

        /** Offered, and the customer may go without it. */
        OPTIONAL,

        /** Not offered at all — the customer always makes their own way. */
        UNAVAILABLE
    }

    /** One itinerary step — a per-language title + description. */
    record ItineraryStep(Translated<String> title, Translated<String> description) {
    }

    /**
     * The live-projection block: the "from …" price group (nullable as a whole; the offer pair set together or
     * not at all) and the <em>displayed</em> social-proof figures (the storefront's "fake" counters, per the
     * live-projection convention). {@code averageRating} is null until rated.
     */
    record Live(
            Currency currency,
            BigDecimal fromPrice,
            BigDecimal fromPriceAfterOffer,
            OfferKind offerKind,
            int bookingCount,
            int reviewCount,
            BigDecimal averageRating,
            Instant liveAt) {
    }

    /** How an offer discounts the "from …" price — a port-owned copy of the catalog's offer kind. */
    enum OfferKind {
        PERCENTAGE_DISCOUNT,
        FIXED_PRICE,
        MINUS_PRICE,
        EARLY_BOOKING
    }
}
