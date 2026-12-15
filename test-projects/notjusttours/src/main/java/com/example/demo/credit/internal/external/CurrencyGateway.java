package com.example.demo.credit.internal.external;

import com.example.demo.credit.internal.domain.RateTable;
import com.example.demo.currency.CurrencyConverter;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Credit's way into the currency module — and the place a missing rate stops being an exception.
 *
 * <p>{@code convertStrict} throws {@code CurrencyException.ExchangeRateRequired} when no rate exists, and
 * that used to travel uncaught out of the balance read, out of the credit port, and into a customer's
 * checkout request. A rate the finance team has not entered yet is not a reason somebody cannot pay.
 *
 * <p>So conversion happens once, up front, into a {@link RateTable} the domain reads: a currency with no rate
 * is simply <em>absent</em> from it, its lots are skipped for this checkout, and the customer pays with the
 * rest of their credit. The gap is reported, not thrown.
 */
@Component("creditCurrencyGateway")
public class CurrencyGateway {

    private final CurrencyConverter converter;

    CurrencyGateway(CurrencyConverter converter) {
        this.converter = converter;
    }

    /**
     * Rates into {@code to} for every currency credit can be held in.
     *
     * <p>Probed with a unit conversion rather than asked for a rate directly, because the converter's
     * published surface is "convert this amount", not "give me the table". One call per currency, four
     * currencies, off a cached rate list.
     */
    public RateTable ratesInto(Currency to) {
        Map<Currency, BigDecimal> rates = new EnumMap<>(Currency.class);
        for (Currency from : Currency.values()) {
            if (from == to) {
                rates.put(from, BigDecimal.ONE);
                continue;
            }
            try {
                rates.put(from, converter.convertStrict(BigDecimal.ONE, from, to));
            } catch (RuntimeException missing) {
                // Absent, not fatal. Lots in this currency sit out this checkout.
            }
        }
        return new RateTable(to, rates);
    }

    /** A single figure, for display. Throws when no rate exists — a total nobody can compute is not zero. */
    public BigDecimal convertStrict(BigDecimal amount, Currency from, Currency to) {
        return converter.convertStrict(amount, from, to);
    }
}
