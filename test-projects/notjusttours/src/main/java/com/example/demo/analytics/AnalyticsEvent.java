package com.example.demo.analytics;

import java.time.Instant;
import java.util.UUID;

/**
 * Analytics requests published <em>to</em> the analytics module by other modules (the storefront), asking it to
 * record a visitor action. Public API (module root) so producers can publish them; analytics listens and persists —
 * a "consumer owns the contract, producers publish" pattern (fitting because a tracking request is not a producer
 * domain event — the storefront has nothing of its own to say, it only asks analytics to record). The module is
 * <strong>event-only</strong>: it never calls out, has no command API, and simply reacts and saves, so tracking adds
 * no synchronous work to the request path. Sealed so the set of tracked actions is explicit.
 */
public sealed interface AnalyticsEvent {

    /** When the action happened. */
    Instant occurredAt();

    /** Who the visitor is — the storefront serves guests and signed-in users alike. */
    enum VisitorType { GUEST, CUSTOMER, SUPPLIER, ADMIN }

    /** What the visitor is browsing on — {@code null} when unknown (e.g. a server-rendered request can't tell). */
    enum DeviceType { MOBILE, WEB }

    /**
     * A storefront visitor viewed an excursion. {@code userId} is the signed-in user's id (or the guest id) — may be
     * null; {@code visitorType} tells them apart. {@code language}/{@code device}/{@code country} are best-effort
     * context and any may be null. <strong>Reacts:</strong> {@code analytics} records one visit row (visit counts per
     * excursion are a fold over these).
     */
    record ExcursionViewed(UUID excursionId, UUID userId, VisitorType visitorType, String language, DeviceType device,
            String country, Instant occurredAt) implements AnalyticsEvent {

        public ExcursionViewed(UUID excursionId, UUID userId, VisitorType visitorType, String language,
                DeviceType device, String country) {
            this(excursionId, userId, visitorType, language, device, country, Instant.now());
        }
    }
}
