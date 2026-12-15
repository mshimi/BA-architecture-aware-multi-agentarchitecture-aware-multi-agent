package com.example.demo.credit.internal.domain;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * The exchange rates that apply to one act, resolved once before the aggregate is touched.
 *
 * <p>Exists so <strong>the domain never calls a currency service.</strong> The use case resolves what it can
 * and hands it in; the aggregate does arithmetic and nothing else. That is not tidiness — it is the fix for a
 * live defect. Conversion currently reaches {@code convertStrict}, which throws
 * {@code CurrencyException.ExchangeRateRequired} when a rate is missing, and that exception travels uncaught
 * out of the balance read, out of the credit port, and into a customer's checkout request.
 *
 * <p>Here, a missing rate is an <em>absence</em>. The lot in that currency is skipped for this checkout, the
 * customer pays with the rest of their credit, and somebody is told a rate is missing. A missing rate must
 * never stop somebody paying.
 */
public record RateTable(Currency to, Map<Currency, BigDecimal> rates) {

    public RateTable {
        rates = rates == null ? Map.of() : Map.copyOf(rates);
    }

    /** No conversion available at all — every foreign lot is skipped. */
    public static RateTable none(Currency to) {
        return new RateTable(to, Map.of());
    }

    /**
     * The rate from {@code from} into {@link #to}, or empty when there is none.
     *
     * <p>A currency converting to itself is always {@code 1} — that is a fact, not a rate, and must not depend
     * on the table being populated.
     */
    public Optional<BigDecimal> rateFrom(Currency from) {
        if (from == to) {
            return Optional.of(BigDecimal.ONE);
        }
        return Optional.ofNullable(rates.get(from));
    }

    /** Whether a lot in {@code from} can be spent on this checkout at all. */
    public boolean canConvert(Currency from) {
        return rateFrom(from).isPresent();
    }
}
