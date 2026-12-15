package com.example.demo.language.internal.infrastructure;

import com.example.demo.language.LanguageEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Tells the frontend to drop its cached language list whenever a language changes. Reacts to any
 * {@link LanguageEvent} (register / activation / required toggle) and fires the
 * {@link LanguageFrontendRevalidator} — the same webhook the admin's manual revalidate endpoint calls.
 *
 * <p>{@code @ApplicationModuleListener} is async + after-commit, so this never blocks or rolls back the
 * language transaction. The outcome is deliberately ignored (the revalidator logs failures) — a missed
 * revalidation only means the cache expires later, never a broken admin action.
 */
@Component
class LanguageCacheRevalidationListener {

    private final LanguageFrontendRevalidator revalidator;

    LanguageCacheRevalidationListener(LanguageFrontendRevalidator revalidator) {
        this.revalidator = revalidator;
    }

    @ApplicationModuleListener
    void on(LanguageEvent event) {
        revalidator.revalidate();
    }
}
