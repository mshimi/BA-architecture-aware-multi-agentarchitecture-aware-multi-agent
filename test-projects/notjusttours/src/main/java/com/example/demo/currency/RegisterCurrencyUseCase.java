package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;

/**
 * Use case: register a new supported currency.
 */
public interface RegisterCurrencyUseCase {

    void execute(Command command);

    /** Register a new supported currency (inactive, non-base, non-sales until activated). */
    record Command(Currency code) {
    }
}