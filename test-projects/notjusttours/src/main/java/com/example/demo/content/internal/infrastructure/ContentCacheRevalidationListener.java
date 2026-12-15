package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.ContentEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Tells the frontend to drop its forever-cached page content whenever a page is saved. Reacts to any
 * {@link ContentEvent} and fires the {@link ContentFrontendRevalidator} — the same webhook the admin's
 * manual revalidate endpoint calls. Mirrors the currency / language cache-revalidation listeners.
 *
 * <p>{@code @ApplicationModuleListener} is async + after-commit, so this never blocks or rolls back the
 * content transaction. The outcome is deliberately ignored (the revalidator logs failures) — a missed
 * revalidation only means the cache expires later, never a broken admin action.
 */
@Component
class ContentCacheRevalidationListener {

    private final ContentFrontendRevalidator revalidator;

    ContentCacheRevalidationListener(ContentFrontendRevalidator revalidator) {
        this.revalidator = revalidator;
    }

    @ApplicationModuleListener
    void on(ContentEvent event) {
        revalidator.revalidate(ContentFrontendRevalidator.Target.CONTENT);
    }
}
