package com.example.demo.catalog.internal.queries.views;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Read-side row for a {@code live_excursions} projection row — the raw projection produced by
 * {@code LiveExcursionViewJooqRepository}, before a web mapper turns it into a storefront view. Same design as the
 * other catalog read rows (e.g. {@link ConfigRow}): a flat record over the table columns, with the string-coded
 * columns coerced to their domain enums.
 *
 * <p>This carries only the {@code live_excursions} projection (state, "from …" price, social proof, lifecycle); the
 * excursion's editorial content is <em>not</em> denormalized here. A read that needs both returns a
 * {@link LiveExcursionDetail} — the whole {@link ExcursionRow} beside this row.
 *
 * <p>The {@code fromPrice*} group is nullable as a whole — all four fields are null while no rate is resolvable —
 * and, when present, {@code fromPriceOfferAmount} / {@code fromPriceOfferKind} are set together (an offer applies)
 * or both null (list price only), matching {@code FromPrice}. {@code removedAt} is null while the row is
 * {@link State#LIVE}; the {@code realAverageRating} / {@code fakeAverageRating} are null until rated.
 */
public record LiveExcursionRow(
        // identity
        UUID id,
        UUID excursionId,
        // storefront card (live projection)
        String slug,
        ExcursionType excursionType,
        TransferRequirement transferRequirement,
        /** Whether a booking pays immediately or awaits supplier confirmation; never null (defaults INSTANT). */
        ConfirmationMode confirmationMode,
        State state,
        // "from …" price (whole group nullable; offer fields set together)
        Currency fromPriceCurrency,
        BigDecimal fromPriceAmount,
        BigDecimal fromPriceOfferAmount,
        OfferKind fromPriceOfferKind,
        // social proof (displayed "fake" vs actual "real")
        int fakeBookingCount,
        int realBookingCount,
        int fakeReviewCount,
        int realReviewCount,
        BigDecimal fakeAverageRating,
        BigDecimal realAverageRating,
        // lifecycle
        Instant liveAt,
        Instant removedAt,
        boolean hasUpcomingDeparture) {

    /**
     * Whether the REAL review figures take the card over: they do the moment a complete real aggregate
     * exists (a count with its average), and the curated (fake) figures cover the cold start. One rule for
     * count and average together — a count from one world with stars from the other would lie twice.
     */
    private boolean realReviewsTakeOver() {
        return realReviewCount > 0 && realAverageRating != null;
    }

    /**
     * The booking count the storefront should DISPLAY: curated padding + earned bookings. Unlike reviews
     * there is no takeover — the curated figure is a floor the real one grows on top of, and the
     * BOOKING_COUNT sort orders by this same sum so the ranking matches the cards.
     */
    public int displayBookingCount() {
        return fakeBookingCount + realBookingCount;
    }

    /** The review count the storefront should DISPLAY — see {@link #realReviewsTakeOver()}. */
    public int displayReviewCount() {
        return realReviewsTakeOver() ? realReviewCount : fakeReviewCount;
    }

    /** The displayed average, same takeover rule as {@link #displayReviewCount()}. */
    public BigDecimal displayAverageRating() {
        return realReviewsTakeOver() ? realAverageRating : fakeAverageRating;
    }
}
