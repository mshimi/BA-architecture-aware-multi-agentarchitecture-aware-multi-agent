package com.example.demo.catalog.internal.domain.commercials.offer;

import com.example.demo.shared.domain.money.Money;

/**
 * The discount an {@link Offer} grants — a sealed set with exactly four members. {@link #apply} computes the
 * price the offer yields from a (gross) base; whether it applies at all is {@link Offer#appliesFor} — this only
 * computes the price an applicable offer produces, so the caller can pick the best one.
 *
 * <p>An in-memory value derived from the persisted offer columns (kind + percent/amount/daysBefore);
 * {@link Offer#offerType()} rebuilds it on demand.
 */
public sealed interface OfferType
        permits OfferType.PercentageDiscount, OfferType.FixedPrice, OfferType.MinusPrice, OfferType.EarlyBooking {

    OfferKind kind();

    /** The final price this offer produces from the gross base. */
    Money apply(Money base);

    /** A percentage (0–100) off the base price. */
    record PercentageDiscount(int percent) implements OfferType {
        @Override
        public OfferKind kind() {
            return OfferKind.PERCENTAGE_DISCOUNT;
        }

        @Override
        public Money apply(Money base) {
            return percentOff(base, percent);
        }
    }

    /** Overrides the base price with a fixed amount (in the excursion's currency). */
    record FixedPrice(Money price) implements OfferType {
        @Override
        public OfferKind kind() {
            return OfferKind.FIXED_PRICE;
        }

        @Override
        public Money apply(Money base) {
            return price;
        }
    }

    /** Subtracts a fixed amount from the base price, clamped at zero. */
    record MinusPrice(Money amount) implements OfferType {
        @Override
        public OfferKind kind() {
            return OfferKind.MINUS_PRICE;
        }

        @Override
        public Money apply(Money base) {
            Money result = base.subtract(amount);
            return result.isNegative() ? Money.zero(base.currency()) : result;
        }
    }

    /** A percentage (0–100) off, gated by a minimum lead time (the days-before check is in {@link Offer#appliesFor}). */
    record EarlyBooking(int percent, int daysBefore) implements OfferType {
        @Override
        public OfferKind kind() {
            return OfferKind.EARLY_BOOKING;
        }

        @Override
        public Money apply(Money base) {
            return percentOff(base, percent);
        }
    }

    /** Apply a whole-number percentage discount to the base amount. */
    private static Money percentOff(Money base, int percent) {
        if (percent <= 0) {
            return base;
        }
        if (percent >= 100) {
            return Money.zero(base.currency());
        }
        return base.percentage(100L - percent); // keep (100 - percent)% of the base
    }
}
