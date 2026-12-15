package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.catalog.internal.external.CurrencyGateway;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;

/**
 * The <strong>storefront</strong> view of a <em>live</em> excursion — the public counterpart to the admin
 * {@code LiveExcursionView}, and its own independent type. Composes the {@link StorefrontExcursionView} and marks
 * it {@link JsonUnwrapped @JsonUnwrapped}, so the excursion's fields serialize flat with the extra {@link Live live}
 * block added. Built by {@link StorefrontExcursionMapper}.
 *
 * <p>{@code liked} is <strong>viewer-specific</strong>: {@code true} when the signed-in visitor has this excursion
 * in their favourites, {@code false} for anyone else (anonymous, guest, or simply not liked). A primitive, so it is
 * always present in the JSON — the storefront reads it to render the heart filled or empty.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StorefrontLiveExcursionView(
        @JsonUnwrapped StorefrontExcursionView excursion,
        Live live,
        boolean liked) {

    /**
     * This view with every price converted to {@code target} using {@code converter} — the excursion's prices (its
     * area-transfer surcharges) and the live "from" prices. Returns {@code this} unchanged when {@code target} is
     * {@code null}.
     */
    public StorefrontLiveExcursionView convertTo(Currency target, CurrencyGateway converter) {
        if (target == null) {
            return this;
        }
        return new StorefrontLiveExcursionView(
                excursion == null ? null : excursion.convertTo(target, converter),
                live == null ? null : live.convertTo(target, converter),
                liked);
    }

    /**
     * This view with the platform markup {@code percentage} applied to every NET price — the excursion's
     * area-transfer surcharges and the live "from" prices — in the excursion's cost currency. Call this
     * <strong>before</strong> {@link #convertTo}. Returns {@code this} when {@code percentage} is {@code null}.
     */
    public StorefrontLiveExcursionView markUp(BigDecimal percentage) {
        if (percentage == null) {
            return this;
        }
        return new StorefrontLiveExcursionView(
                excursion == null ? null : excursion.markUp(percentage),
                live == null ? null : live.markUp(percentage),
                liked);
    }

    /**
     * The live-projection block: lifecycle {@link State state}, the storefront "from …" price (list + after-offer),
     * the displayed social-proof figures, and the lifecycle timestamps. Prices are in {@link #currency}
     * (the excursion's cost currency until converted for display); {@code fromPriceAfterOffer} / {@code offerKind}
     * are null when no offer applies.
     */
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Live(
            State state,
            Currency currency,
            BigDecimal fromPrice,
            BigDecimal fromPriceAfterOffer,
            OfferKind offerKind,
            int bookingCount,
            int reviewCount,
            BigDecimal averageRating,
            /** ON-REQUEST: {@code true} = the supplier must confirm before payment — the card/detail badge fact. */
            boolean onRequest,
            /** At least one non-past sellable date in the live projection; final quotes remain authoritative. */
            boolean hasUpcomingDeparture,
            Instant liveAt,
            Instant removedAt) {

        /**
         * This live block with its "from" prices converted from {@link #currency} to {@code target} (and
         * {@code currency} relabelled to {@code target}). Returns {@code this} when there is nothing to convert
         * (no target / no source currency / already the target).
         */
        public Live convertTo(Currency target, CurrencyGateway converter) {
            if (target == null || currency == null || target == currency) {
                return this;
            }
            return new Live(state, target,
                    converter.convert(fromPrice, currency, target),
                    converter.convert(fromPriceAfterOffer, currency, target),
                    offerKind, bookingCount, reviewCount, averageRating, onRequest, hasUpcomingDeparture, liveAt, removedAt);
        }

        /** This block with the markup {@code percentage} applied to its NET "from" prices (in {@link #currency}). */
        public Live markUp(BigDecimal percentage) {
            return new Live(state, currency,
                    StorefrontMarkup.apply(fromPrice, percentage, currency),
                    StorefrontMarkup.apply(fromPriceAfterOffer, percentage, currency),
                    offerKind, bookingCount, reviewCount, averageRating, onRequest, hasUpcomingDeparture, liveAt, removedAt);
        }
    }
}
