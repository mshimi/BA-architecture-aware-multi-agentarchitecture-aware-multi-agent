package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.FaqEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Tells the frontend to drop its forever-cached FAQ list whenever a FAQ changes (add / remove / activate /
 * deactivate). Reacts to any {@link FaqEvent} and fires the {@link ContentFrontendRevalidator} — the same
 * webhook the admin's manual revalidate endpoint calls. Mirrors the content / currency / language
 * cache-revalidation listeners.
 *
 * <p>{@code @ApplicationModuleListener} is async + after-commit, so it never blocks or rolls back the FAQ
 * change. The outcome is deliberately ignored (the revalidator logs failures) — a missed revalidation only
 * means the cache expires later, never a broken admin action.
 */
@Component
class FaqCacheRevalidationListener {

    private final ContentFrontendRevalidator revalidator;

    FaqCacheRevalidationListener(ContentFrontendRevalidator revalidator) {
        this.revalidator = revalidator;
    }

    @ApplicationModuleListener
    void on(FaqEvent event) {
        revalidator.revalidate(ContentFrontendRevalidator.Target.FAQS);
    }
}
