package com.example.demo.catalog;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.Optional;
import java.util.UUID;

/**
 * The {@code catalog} module's public port for a live storefront <strong>card</strong> — the small set of display
 * fields another module (e.g. {@code booking}, to render a cart line) needs about an excursion, keyed by its
 * {@code excursionId}. Like {@link BookingPricing}, it is an interface plus its own value type living in the module
 * root; the implementation lives under {@code internal} and is cached (the house Caffeine pattern).
 *
 * <p>A card is returned <strong>only when the excursion is currently live</strong> (published and sellable). An empty
 * result therefore means "no longer sellable" — a caller uses this as a freshness / security gate (e.g. drop a cart
 * item whose excursion has been unpublished or removed). Geography is <em>not</em> resolved here: the card carries the
 * raw {@code cityId} and the caller hydrates the city / country names via the {@code geography} module.
 */
public interface ExcursionCardQueries {

    /** The live storefront card for {@code excursionId}, or empty when the excursion is not currently live. */
    Optional<ExcursionCard> liveCard(UUID excursionId);

    /**
     * The display fields of a live excursion: its {@code title}, {@link ExcursionType type}, {@code coverImageId}
     * and owning {@code cityId} (all from the catalog), plus the canonical {@code slug} and the meeting point
     * (per-language {@code meetingPointDescription} + language-neutral {@code meetingPointAddress}, both
     * {@code null} when the excursion has none) — so a cart line without a hotel pickup can tell the guest
     * where to go. The caller resolves the city / country names from {@code cityId} through the {@code geography}
     * module.
     */
    record ExcursionCard(UUID excursionId, String slug, Translated<String> title, ExcursionType type,
            UUID coverImageId, UUID cityId, UUID supplierId, Translated<String> meetingPointDescription,
            String meetingPointAddress) {
    }

    /** How an excursion is priced / structured — a port-owned copy of the catalog's excursion type. */
    enum ExcursionType {
        SHARED,
        PRIVATE
    }
}
