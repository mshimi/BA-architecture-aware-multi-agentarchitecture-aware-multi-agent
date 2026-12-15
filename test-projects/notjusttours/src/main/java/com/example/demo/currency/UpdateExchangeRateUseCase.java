package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;

/**
 * Use case: set or update a currency's exchange rate against the current base currency.
 */
public interface UpdateExchangeRateUseCase {

    void execute(Command command);

    /**
     * Set {@code code}'s exchange rate to {@code rateToBase} against the current base currency.
     *
     * <p>Direction: {@code 1 unit of the base = rateToBase units of code} — units of this currency
     * per one unit of base. Worked example: base {@code EUR}, command {@code (USD, 1.08)} ⇒
     * {@code 1 EUR = 1.08 USD}. Entering the reciprocal (0.926) would invert every converted price
     * on the platform, so admin UIs should spell the direction out next to the input.
     */
    record Command(Currency code, BigDecimal rateToBase) {
    }
}
