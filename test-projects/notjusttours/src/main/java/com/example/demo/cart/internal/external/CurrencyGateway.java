package com.example.demo.cart.internal.external;

import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.currency.CurrencyConverter;
import com.example.demo.currency.CurrencyException;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code currency} module — the single place the booking module converts money
 * across currencies. Wraps {@link CurrencyConverter}. The thinnest gateway: {@code BigDecimal} / {@link Currency} are
 * shared-kernel types, so they pass through unchanged and it defines no DTO.
 */
@Component("cartCurrencyGateway")
public class CurrencyGateway {

    private final CurrencyConverter converter;

    CurrencyGateway(CurrencyConverter converter) {
        this.converter = converter;
    }

    /**
     * Convert {@code amount} from {@code from} to {@code to} for <strong>display</strong> — best-effort, so a
     * missing rate yields the amount unconverted (the raw number relabelled). Never use it for an amount that will
     * be charged, settled or paid out; use {@link #convertStrict} there.
     */
    public BigDecimal convert(BigDecimal amount, Currency from, Currency to) {
        return converter.convert(amount, from, to);
    }

    /**
     * Convert an amount of money that will actually move. A missing rate raises
     * {@link OrderException.NotReadyForPayment} rather than charging the customer a number in the wrong unit — an
     * EGP 5000 line under a USD cookie would otherwise be charged as USD 5000.
     *
     * @throws OrderException.NotReadyForPayment if either currency has no exchange rate
     */
    public BigDecimal convertStrict(BigDecimal amount, Currency from, Currency to) {
        try {
            return converter.convertStrict(amount, from, to);
        } catch (CurrencyException.ExchangeRateRequired e) {
            // Translated at the boundary: the cart module's callers switch over OrderException, and a currency
            // module exception leaking through the gateway would be an unmapped 500.
            throw new OrderException.NotReadyForPayment(
                    "no exchange rate to convert " + from + " to " + to);
        }
    }
}
