package com.example.demo.catalog.internal.domain.live;

import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * The storefront "from …" price of a {@link LiveExcursion} — a value object.
 *
 * <p>The cheapest sellable rate across the excursion's rate window, shown on the catalog card. It carries both
 * the plain {@link #amount} (the list price) and, when a discount applies, the {@link #offerAmount} the same
 * departure sells for after the best offer together with that offer's {@link #offerKind} — the two amounts
 * share a single {@link #currency}, so they are stored as bare amounts rather than two {@code Money}s.
 * {@code offerAmount} and {@code offerKind} are both null when no offer applies (then only the list price is
 * shown) and both present otherwise.
 */
@Embeddable
public record FromPrice(
        @Enumerated(EnumType.STRING) Currency currency,
        BigDecimal amount,
        BigDecimal offerAmount,
        @Enumerated(EnumType.STRING) OfferKind offerKind)
        implements Serializable {

    public FromPrice {
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        if ((offerAmount == null) != (offerKind == null)) {
            throw new IllegalArgumentException("offerAmount and offerKind must be set together");
        }
        amount = amount.setScale(currency.fractionDigits(), RoundingMode.HALF_UP);
        if (offerAmount != null) {
            offerAmount = offerAmount.setScale(currency.fractionDigits(), RoundingMode.HALF_UP);
        }
    }

    /** List price only — no offer applies. */
    public static FromPrice of(BigDecimal amount, Currency currency) {
        return new FromPrice(currency, amount, null, null);
    }

    /** List price plus the discounted price after the best applicable offer of the given kind. */
    public static FromPrice withOffer(BigDecimal amount, BigDecimal offerAmount, OfferKind offerKind,
            Currency currency) {
        return new FromPrice(currency, amount, offerAmount, offerKind);
    }

    /** Whether a discount applies — i.e. an {@link #offerAmount} / {@link #offerKind} is present. */
    public boolean hasOffer() {
        return offerAmount != null;
    }
}