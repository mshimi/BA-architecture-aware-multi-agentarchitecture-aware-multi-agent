package com.example.demo.shared.domain.money;

import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Objects;

/**
 * A monetary amount in a specific {@link Currency} — a shared-kernel value object.
 *
 * <p>An amount is meaningless without its currency, so the two always travel together. The amount is
 * normalised to the currency's {@link Currency#fractionDigits() fraction digits} (rounding {@code HALF_UP}) so
 * value equality is well-defined ({@code 1.5 USD} equals {@code 1.50 USD}). Arithmetic ({@link #add}/
 * {@link #subtract}) requires the operands to share a currency — there is no implicit FX conversion here; that
 * is the job of the {@code currency} module's exchange rates.
 *
 * <p><strong>Do the arithmetic here, not on {@link BigDecimal}.</strong> {@link #multiply}, {@link #percentage},
 * {@link #divide} and {@link #allocate} exist so the rounding policy is decided once, in this class, instead of
 * being re-decided at every call site that unwraps {@link #amount()} — which is how the codebase ended up with
 * hard-coded {@code setScale(2)}, {@code movePointLeft(2)} and ad-hoc division scales sitting side by side
 * (shared F1). Where a total is split into parts that must add back up to it, {@code allocate} is the only
 * correct option: dividing and rounding each part independently lets the parts drift from the total.
 *
 * <p><strong>Persistence is the parent's choice.</strong> This VO declares no column shape, so the embedding
 * entity decides how to store it — e.g. {@code @AttributeOverride}s for the {@code amount}/{@code currency}
 * columns and their precision, or {@code @JdbcTypeCode(SqlTypes.JSON)} to persist the whole value as JSONB. The
 * {@code @Enumerated(STRING)} on {@code currency} is only a safe default for column mapping (avoids fragile
 * ordinal storage) and is ignored when the value is mapped as JSON.
 */
@Embeddable
public record Money(
        BigDecimal amount,
        @Enumerated(EnumType.STRING) Currency currency)
        implements Serializable, Comparable<Money> {

    public Money {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        amount = amount.setScale(currency.fractionDigits(), RoundingMode.HALF_UP);
    }

    public static Money of(BigDecimal amount, Currency currency) {
        return new Money(amount, currency);
    }

    /** Zero in the given currency. */
    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money subtract(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    /**
     * {@code this × factor} — a quantity, e.g. a per-person price for a party of four.
     *
     * <p>Rounds <strong>once</strong>, HALF_UP at the currency's fraction digits, like every other operation here.
     * That is the whole point of these methods existing (F1): the same multiply-and-round was written out at 15+
     * call sites on raw {@link BigDecimal}, and they had already drifted apart — hard-coded {@code setScale(2)},
     * {@code movePointLeft(2)}, ad-hoc division scales.
     */
    public Money multiply(long factor) {
        return new Money(amount.multiply(BigDecimal.valueOf(factor)), currency);
    }

    /** {@code this × factor} for a fractional factor (a rate, a ratio); rounded once, HALF_UP at the currency. */
    public Money multiply(BigDecimal factor) {
        Objects.requireNonNull(factor, "factor must not be null");
        return new Money(amount.multiply(factor), currency);
    }

    /**
     * {@code percent}% of this amount — {@code percent} is a whole-percentage figure, so {@code 15} means 15%,
     * not 1500%. The division by 100 is exact (no scale needed), and the single rounding happens on the way into
     * the returned value.
     */
    public Money percentage(BigDecimal percent) {
        Objects.requireNonNull(percent, "percent must not be null");
        return new Money(amount.multiply(percent).movePointLeft(2), currency);
    }

    /** {@code percent}% of this amount, for the common whole-number case. */
    public Money percentage(long percent) {
        return percentage(BigDecimal.valueOf(percent));
    }

    /**
     * {@code this ÷ divisor}, rounded HALF_UP at the currency's fraction digits.
     *
     * <p>Rounding means the result <em>times</em> {@code divisor} may not be this amount again — when the parts
     * have to add back up to the whole (splitting a total across order lines, a refund across participants), use
     * {@link #allocate(int)} or {@link #allocate(int...)} instead.
     */
    public Money divide(long divisor) {
        if (divisor == 0) {
            throw new IllegalArgumentException("cannot divide " + this + " by zero");
        }
        return new Money(amount.divide(BigDecimal.valueOf(divisor), currency.fractionDigits(), RoundingMode.HALF_UP),
                currency);
    }

    /**
     * Split into {@code parts} equal shares that <strong>sum back to this amount exactly</strong>. The remaining
     * minor units go to the earliest shares, one each — so {@code 10.00 EUR} over 3 is
     * {@code [3.34, 3.33, 3.33]}, never {@code [3.33, 3.33, 3.33]} with a cent unaccounted for.
     */
    public Money[] allocate(int parts) {
        if (parts < 1) {
            throw new IllegalArgumentException("cannot allocate " + this + " over " + parts + " parts");
        }
        int[] equal = new int[parts];
        Arrays.fill(equal, 1);
        return allocate(equal);
    }

    /**
     * Split in proportion to {@code ratios}, with the parts summing back to this amount exactly (largest-remainder
     * apportionment). Use this wherever a total is divided up and the pieces are then persisted or charged
     * separately: rounding each piece independently lets the pieces drift from the total by a cent per piece, which
     * is exactly the drift F1 flags in the booking splits.
     *
     * <p>Ratios must be non-negative and not all zero. A zero ratio gets zero — remainders are only handed to
     * parts with a share to begin with, so a zero-weight part never collects a stray cent. Works on negative
     * amounts too (a refund), since the remainder is distributed in the amount's own direction.
     */
    public Money[] allocate(int... ratios) {
        Objects.requireNonNull(ratios, "ratios must not be null");
        if (ratios.length == 0) {
            throw new IllegalArgumentException("cannot allocate " + this + " over no parts");
        }
        long total = 0;
        for (int ratio : ratios) {
            if (ratio < 0) {
                throw new IllegalArgumentException("allocation ratios must not be negative");
            }
            total += ratio;
        }
        if (total == 0) {
            throw new IllegalArgumentException("allocation ratios must not all be zero");
        }

        // Work in minor units so the split is exact by construction: no rounding, just integer division and a
        // remainder to hand out. `unscaled` is safe because the amount is already normalised to fractionDigits.
        BigDecimal unit = BigDecimal.ONE.movePointLeft(currency.fractionDigits());
        long minorUnits = amount.movePointRight(currency.fractionDigits()).longValueExact();
        long[] shares = new long[ratios.length];
        long distributed = 0;
        for (int i = 0; i < ratios.length; i++) {
            shares[i] = minorUnits * ratios[i] / total;   // truncates toward zero, in the amount's own direction
            distributed += shares[i];
        }
        long remainder = minorUnits - distributed;
        long step = remainder < 0 ? -1 : 1;
        for (int i = 0; remainder != 0; i = (i + 1) % ratios.length) {
            if (ratios[i] > 0) {
                shares[i] += step;
                remainder -= step;
            }
        }

        Money[] allocated = new Money[shares.length];
        for (int i = 0; i < shares.length; i++) {
            allocated[i] = new Money(BigDecimal.valueOf(shares[i]).multiply(unit), currency);
        }
        return allocated;
    }

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount);
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other must not be null");
        if (currency != other.currency) {
            throw new IllegalArgumentException(
                    "Cannot operate on different currencies: " + currency + " vs " + other.currency);
        }
    }
}