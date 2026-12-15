package com.example.demo.catalog.internal.web.views;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.domain.live.State;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Builder;

/**
 * The presentation view of a <em>live</em> excursion: the whole {@link ExcursionView} plus the live-projection
 * block. Records are {@code final} and cannot be {@code extends}-ed, so this composes the excursion view and marks
 * it {@link JsonUnwrapped @JsonUnwrapped} — the excursion's fields serialize <strong>flat</strong> at the top level,
 * so the JSON reads as an {@link ExcursionView} with the extra {@link Live live} object added (the "is-an
 * ExcursionView plus live data" shape). Built by {@link ExcursionViewMapper}; {@code @JsonInclude(NON_NULL)} drops
 * unset fields exactly as {@link ExcursionView} does.
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record LiveExcursionView(
        @JsonUnwrapped ExcursionView excursion,
        Live live) {

    /**
     * The live-projection block: lifecycle {@link State state}, the storefront "from …" price (list + after-offer),
     * the displayed social-proof figures, and the lifecycle timestamps. Prices share the excursion's cost
     * {@link Currency currency}; {@code fromPriceAfterOffer} / {@code offerKind} are null when no offer applies.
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
            Instant liveAt,
            Instant removedAt) {
    }
}
