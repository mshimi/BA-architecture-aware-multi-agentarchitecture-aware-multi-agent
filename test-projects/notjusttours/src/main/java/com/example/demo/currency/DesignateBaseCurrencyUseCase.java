package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.Map;

/**
 * Use case: designate the single base currency, demoting whichever currency was base before.
 *
 * <p>Re-basing invalidates every rate quoted against the old base. The command can carry the
 * replacement rates — quoted against the <em>new</em> base — so the catalog swaps quotes in one
 * commit and pricing never sees a rate-less gap; members without a replacement are deactivated and
 * dropped from sales until an admin re-enters their rate.
 */
public interface DesignateBaseCurrencyUseCase {

    void execute(Command command);

    /**
     * Designate {@code code} as the single base currency.
     *
     * @param newRates replacement rates against the new base, keyed by currency — {@code 1 unit of
     *                 the new base = rate units of that currency} (new base EUR, entry
     *                 {@code USD → 1.08} ⇒ {@code 1 EUR = 1.08 USD}). May be empty; must not
     *                 contain {@code code} itself (its rate is intrinsically 1).
     */
    record Command(Currency code, Map<Currency, BigDecimal> newRates) {
        public Command {
            newRates = newRates == null ? Map.of() : Map.copyOf(newRates);
        }

        /** Re-base without replacement rates: every other member ends up rate-less and inactive. */
        public Command(Currency code) {
            this(code, Map.of());
        }
    }
}
