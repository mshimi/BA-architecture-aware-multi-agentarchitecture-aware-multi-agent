package com.example.demo.currency.internal.queries;

import com.example.demo.currency.CurrencyConverter;
import com.example.demo.currency.CurrencyException;
import com.example.demo.currency.CurrencyView;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The {@link CurrencyConverter} implementation. Converts through the base currency using each currency's cached
 * {@code rateToBase} (units of that currency per one unit of base): {@code result = amount × rateToBase(to) ÷
 * rateToBase(from)}, rounded to the target currency's fraction digits. The base currency's rate is taken as
 * {@code 1} when it carries no explicit rate. Rates come from {@link CurrencyDetailCache} (the same cached list the
 * queries filter), so conversion never hits the database on the hot path.
 */
@Component
class ExchangeRateConverter implements CurrencyConverter {

    private final CurrencyDetailCache cache;

    ExchangeRateConverter(CurrencyDetailCache cache) {
        this.cache = cache;
    }

    @Override
    public BigDecimal convert(BigDecimal amount, Currency from, Currency to) {
        if (amount == null || from == null || to == null || from == to) {
            return amount;
        }
        List<CurrencyView.Detail> details = cache.details();
        Currency base = baseOf(details);
        BigDecimal rateFrom = rateOf(details, base, from);
        BigDecimal rateTo = rateOf(details, base, to);
        if (rateFrom == null || rateTo == null || rateFrom.signum() == 0) {
            return amount; // a rate is missing — return the amount unconverted rather than failing
        }
        return apply(amount, rateFrom, rateTo, to);
    }

    @Override
    public BigDecimal convertStrict(BigDecimal amount, Currency from, Currency to) {
        if (amount == null || from == null || to == null || from == to) {
            return amount;
        }
        List<CurrencyView.Detail> details = cache.details();
        Currency base = baseOf(details);
        BigDecimal rateFrom = rateOf(details, base, from);
        BigDecimal rateTo = rateOf(details, base, to);
        // Which side is missing matters to whoever reads the error, so report that side specifically.
        if (rateFrom == null || rateFrom.signum() == 0) {
            throw new CurrencyException.ExchangeRateRequired(from);
        }
        if (rateTo == null) {
            throw new CurrencyException.ExchangeRateRequired(to);
        }
        return apply(amount, rateFrom, rateTo, to);
    }

    private static BigDecimal apply(BigDecimal amount, BigDecimal rateFrom, BigDecimal rateTo, Currency to) {
        return amount.multiply(rateTo).divide(rateFrom, to.fractionDigits(), RoundingMode.HALF_UP);
    }

    /** The current base currency, or {@code null} when none is designated (no rate is usable then). */
    private static Currency baseOf(List<CurrencyView.Detail> details) {
        for (CurrencyView.Detail detail : details) {
            if (detail.base()) {
                return detail.code();
            }
        }
        return null;
    }

    /**
     * The currency's {@code rateToBase}, or {@code 1} for the base currency when it has none;
     * {@code null} if absent. A rate quoted against anything but the <em>current</em> base is treated
     * as missing — the stored quote base exists precisely so mixed-base corruption (a D2-style race, a
     * manual DB edit) fails the conversion instead of sailing through with numbers from two regimes.
     */
    private static BigDecimal rateOf(List<CurrencyView.Detail> details, Currency base, Currency code) {
        for (CurrencyView.Detail detail : details) {
            if (detail.code() == code) {
                if (detail.rateToBase() != null && detail.rateBaseCurrency() == base) {
                    return detail.rateToBase();
                }
                return detail.base() ? BigDecimal.ONE : null;
            }
        }
        return null;
    }
}
