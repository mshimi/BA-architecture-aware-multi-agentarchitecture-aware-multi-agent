package com.example.demo.currency.internal.infrastructure;

import com.example.demo.currency.CurrencyEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Tells the frontend to drop its cached currency list whenever a currency changes. Reacts to any
 * {@link CurrencyEvent} (register / activation / sales / base / rate) and fires the
 * {@link CurrencyFrontendRevalidator} — the same webhook the admin's manual revalidate endpoint calls.
 * Mirrors the language module's cache-revalidation listener.
 *
 * <p>{@code @ApplicationModuleListener} is async + after-commit, so this never blocks or rolls back the
 * currency transaction. The outcome is deliberately ignored (the revalidator logs failures) — a missed
 * revalidation only means the cache expires later, never a broken admin action.
 */
@Component
class CurrencyCacheRevalidationListener {

    private final CurrencyFrontendRevalidator revalidator;

    CurrencyCacheRevalidationListener(CurrencyFrontendRevalidator revalidator) {
        this.revalidator = revalidator;
    }

    @ApplicationModuleListener
    void on(CurrencyEvent event) {
        revalidator.revalidate();
    }
}
