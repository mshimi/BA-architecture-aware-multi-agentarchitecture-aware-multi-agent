package com.example.demo.content;

import java.time.Instant;

/**
 * Events emitted by the content module's FAQ store — part of its public API (module root), so other modules may react
 * via {@code @ApplicationModuleListener}. Drives the frontend SSR-cache revalidation: the storefront caches the FAQ
 * list <strong>forever</strong> and any change (add / remove / activate / deactivate) busts it.
 *
 * <p>Sealed: the set is closed, so consumers can exhaustively {@code switch}.
 */
public sealed interface FaqEvent {

    /** When the event occurred. */
    Instant occurredAt();

    /** A FAQ was added, removed, or had its active state changed — the storefront's cached FAQ list is now stale. */
    record Changed(Instant occurredAt) implements FaqEvent {
        public Changed() {
            this(Instant.now());
        }
    }
}
