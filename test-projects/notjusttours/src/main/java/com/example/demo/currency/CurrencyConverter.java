package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;

/**
 * Converts a money amount between currencies using the stored exchange rates (each currency's rate to the base).
 * The single public seam other modules use to display prices in a visitor's chosen currency, without depending on
 * the currency read model.
 *
 * <p>Two variants, and the choice between them is a correctness decision, not a style one:
 *
 * <ul>
 *   <li>{@link #convert} is <strong>best-effort</strong> — a missing rate yields the amount unconverted, i.e. the
 *       raw number relabelled as the target currency. Acceptable only where the value is <em>displayed</em> and a
 *       stale-looking price is better than a blank page.</li>
 *   <li>{@link #convertStrict} <strong>fails</strong> on a missing rate. Every path where the number becomes money
 *       that actually moves — the amount charged, a settlement, a payout — must use it: silently treating EGP 5000
 *       as USD 5000 overcharges by ~50×, and the reverse undercharges by the same factor.</li>
 * </ul>
 *
 * <p>Same-currency (or a {@code null} amount / currency) returns the amount unchanged in both. The result is rounded
 * to the target currency's fraction digits.
 */
public interface CurrencyConverter {

    /**
     * Best-effort: the {@code amount} (in {@code from}) expressed in {@code to}. {@code null} when {@code amount} is
     * {@code null}; the amount <em>unchanged</em> when {@code from == to} or a rate is missing.
     *
     * <p>Display only. A caller that cannot distinguish "converted" from "returned unconverted" must not use the
     * result as an amount of money — use {@link #convertStrict} there, or present the value as unconverted.
     */
    BigDecimal convert(BigDecimal amount, Currency from, Currency to);

    /**
     * As {@link #convert}, but throws {@link CurrencyException.ExchangeRateRequired} when either currency has no
     * usable rate, rather than returning the amount unconverted.
     *
     * @throws CurrencyException.ExchangeRateRequired if {@code from} or {@code to} has no exchange rate
     */
    BigDecimal convertStrict(BigDecimal amount, Currency from, Currency to);
}
