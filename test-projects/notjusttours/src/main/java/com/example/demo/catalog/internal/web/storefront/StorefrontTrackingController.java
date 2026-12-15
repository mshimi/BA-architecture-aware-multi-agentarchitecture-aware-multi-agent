package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.analytics.AnalyticsEvent;
import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Storefront activity beacons ({@code /api/track/**} — any authenticated visitor: a guest or a signed-in user, both
 * of whom carry a JWT; <strong>not</strong> under {@code /api/public/**}, which is deliberately token-blind so
 * {@code @CurrentUser} couldn't tell the visitor apart there). The storefront fires these when a visitor does
 * something worth counting; the endpoint adds the visitor context (from {@code @CurrentUser}) and publishes an
 * {@link AnalyticsEvent} for the event-only {@code analytics} module to record. Fire-and-forget (202): it does no
 * work beyond publishing, so tracking never slows a page. {@code @Transactional} so the published event is durably
 * registered for analytics' after-commit listener.
 */
@RestController
@RequestMapping("/api/track")
class StorefrontTrackingController {

    /** A repeat view of the same excursion by the same visitor within this window is not a new fact. */
    private static final java.time.Duration DEDUPE_WINDOW = java.time.Duration.ofMinutes(30);
    /** Views per visitor per hour beyond which the beacon is treated as abuse and dropped (finding F5). */
    private static final int HOURLY_CAP = 120;

    private final ApplicationEventPublisher events;

    /**
     * Best-effort, node-local abuse guards (F5): the beacon accepts any authenticated token, so without them
     * one visitor can inflate "most viewed" at will. Dropped beacons still answer 202 — the endpoint is
     * fire-and-forget and must not become an oracle for what was counted.
     */
    private final com.github.benmanes.caffeine.cache.Cache<String, Boolean> recentViews =
            com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
                    .maximumSize(100_000).expireAfterWrite(DEDUPE_WINDOW).build();
    private final com.github.benmanes.caffeine.cache.Cache<UUID, java.util.concurrent.atomic.AtomicInteger>
            hourlyViews = com.github.benmanes.caffeine.cache.Caffeine.newBuilder()
                    .maximumSize(50_000).expireAfterWrite(java.time.Duration.ofHours(1)).build();

    StorefrontTrackingController(ApplicationEventPublisher events) {
        this.events = events;
    }

    /** Record that the visitor viewed an excursion. The body carries what the client knows (language / device). */
    @PostMapping("/excursion-view")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Transactional
    void excursionView(@CurrentUser UserRole visitor, @Valid @RequestBody ExcursionViewRequest request,
            @RequestHeader(value = "CF-IPCountry", required = false) String country) {
        UUID visitorId = visitorId(visitor);
        if (recentViews.asMap().putIfAbsent(visitorId + "|" + request.excursionId(), Boolean.TRUE) != null) {
            return; // same visitor, same excursion, within the window — a reload, not a visit
        }
        if (hourlyViews.get(visitorId, ignored -> new java.util.concurrent.atomic.AtomicInteger())
                .incrementAndGet() > HOURLY_CAP) {
            return; // beyond any human browsing rate — drop silently
        }
        events.publishEvent(new AnalyticsEvent.ExcursionViewed(
                request.excursionId(),
                visitorId,
                visitorType(visitor),
                request.language(),
                request.device(), // nullable — the client sends it when it knows
                country));
    }

    private static UUID visitorId(UserRole visitor) {
        return switch (visitor) {
            case UserRole.AuthenticatedRole authenticated -> authenticated.id();
            case UserRole.GuestRole guest -> guest.guestId();
        };
    }

    private static AnalyticsEvent.VisitorType visitorType(UserRole visitor) {
        return switch (visitor) {
            case UserRole.AdminRole ignored -> AnalyticsEvent.VisitorType.ADMIN;
            case UserRole.SupplierRole ignored -> AnalyticsEvent.VisitorType.SUPPLIER;
            case UserRole.CustomerRole ignored -> AnalyticsEvent.VisitorType.CUSTOMER;
            case UserRole.GuestRole ignored -> AnalyticsEvent.VisitorType.GUEST;
        };
    }

    /** The client-supplied context for an excursion view — the excursion, plus best-effort language / device. */
    record ExcursionViewRequest(@NotNull UUID excursionId,
            @jakarta.validation.constraints.Size(max = 32) String language, AnalyticsEvent.DeviceType device) {
    }
}
