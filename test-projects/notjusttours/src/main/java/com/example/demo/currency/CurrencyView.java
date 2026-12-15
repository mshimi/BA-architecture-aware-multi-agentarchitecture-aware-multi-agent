package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;

/**
 * Read models for a supported currency. Purpose-built for the query (read) side of CQRS, decoupled
 * from the {@code AppCurrency} JPA aggregate so reads never depend on the write model.
 *
 * <p>The descriptive attributes (symbol, symbol position, decimal digits) live on the {@link Currency}
 * enum, so they are <em>derived</em> from {@link #code()} rather than carried as fields — keeping the
 * view constructable straight from a JPQL projection over the persisted columns.
 */
public sealed interface CurrencyView {

    /** The currency identity. */
    Currency code();

    /** Display symbol, e.g. {@code "$"} — derived from {@link #code()}. */
    default String symbol() {
        return code().symbol();
    }

    /** Whether the symbol sits before or after the amount — derived from {@link #code()}. */
    default Currency.SymbolPosition symbolPosition() {
        return code().symbolPosition();
    }

    /** Number of decimal places used when formatting — derived from {@link #code()}. */
    default int fractionDigits() {
        return code().fractionDigits();
    }

    /**
     * Full projection for the admin currency management view. Carries the {@code code} plus the
     * persisted state; descriptive attributes are derived from the enum.
     *
     * @param code             the currency identity
     * @param active           eligible to be selected / displayed
     * @param base             the base currency that rates are expressed against
     * @param sales            client-facing (shown in the public currency switcher)
     * @param rateToBase       exchange rate — {@code 1 base unit = rateToBase units of this
     *                         currency}; {@code null} if none is set yet
     * @param rateBaseCurrency the base the rate was quoted against — consumers must treat a rate
     *                         quoted against anything but the current base as missing (defense
     *                         against mixed-base corruption); {@code null} when there is no rate
     * @param rateUpdatedAt    when the rate was last set — rates are manual-only, so this is the
     *                         staleness signal the admin screen shows; {@code null} when there is no
     *                         rate or the row predates the column
     */
    record Detail(
            Currency code,
            boolean active,
            boolean base,
            boolean sales,
            BigDecimal rateToBase,
            Currency rateBaseCurrency,
            java.time.Instant rateUpdatedAt) implements CurrencyView {
    }
}
