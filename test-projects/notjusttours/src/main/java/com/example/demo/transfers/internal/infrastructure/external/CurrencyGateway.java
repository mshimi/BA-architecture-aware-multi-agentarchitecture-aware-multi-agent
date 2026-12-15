package com.example.demo.transfers.internal.infrastructure.external;

import com.example.demo.currency.CurrencyConverter;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code currency} module — the single place the transfers module converts money
 * across currencies. Wraps {@link CurrencyConverter}. ({@link Currency} and {@link BigDecimal} are shared-kernel
 * value types the transfers domain already uses, so they are carried through as-is.)
 */
@Component
public class CurrencyGateway {

    private final CurrencyConverter converter;

    CurrencyGateway(CurrencyConverter converter) {
        this.converter = converter;
    }

    /**
     * Convert {@code amount} from one currency to another, best-effort (mirrors {@link CurrencyConverter#convert}):
     * a missing rate yields the amount unconverted.
     *
     * <p><strong>Open item (currency Q1 / decision D5):</strong> the two call sites are the quote's display price
     * ({@code TransferQuoteService}) and the base-currency sort key ({@code TransferLiveFactory}), both display
     * values where degrading beats failing. But a quoted price is what the customer then adds to their cart, so if
     * the quote figure is ever carried into the cart item's breakdown rather than re-derived, this call has to move
     * to {@link CurrencyConverter#convertStrict}. Tracked in the transfers module review, not fixed here.
     */
    public BigDecimal convert(BigDecimal amount, Currency from, Currency to) {
        return converter.convert(amount, from, to);
    }
}
