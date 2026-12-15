package com.example.demo.content;

import java.time.Instant;

/**
 * Events emitted by the content module's page aggregate — part of its public API (module root, not {@code internal}),
 * so other modules may react via {@code @ApplicationModuleListener}. Currently this drives the frontend SSR-cache
 * revalidation: the storefront caches page content <strong>forever</strong> and a save busts it.
 *
 * <p>Sealed: the set of content events is closed, so consumers can exhaustively {@code switch} over them.
 */
public sealed interface ContentEvent {

    /** When the event occurred. */
    Instant occurredAt();

    /** A page's content was saved (created or replaced wholesale). */
    record PageContentSaved(String pageKey, Instant occurredAt) implements ContentEvent {
        public PageContentSaved(String pageKey) {
            this(pageKey, Instant.now());
        }
    }

    /** A page's locale-readiness flags were replaced (SEO batch 3) — busts the same frontend content cache. */
    record PageReadinessChanged(String pageKey, Instant occurredAt) implements ContentEvent {
        public PageReadinessChanged(String pageKey) {
            this(pageKey, Instant.now());
        }
    }
}
