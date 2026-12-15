package com.example.demo.geography.internal.external;

import com.example.demo.geography.internal.external.GooglePlacesClient.Suggestion;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/**
 * The brake between the public search and Google's invoice. Two fixed windows (the house Caffeine
 * counter idiom — see MediaUploadController / AuthRateLimitFilter): a per-client minute window and a
 * global daily budget. Breaching either is NOT an error — the search silently answers from the
 * database alone, which is indistinguishable from Google having nothing to add. Also keeps the
 * suggestion names for a while: the adopt step needs the name the traveller clicked, and the
 * Essentials details call deliberately cannot return one.
 */
@Component
class PlacesQuotaGuard {

    private final PlacesProperties properties;

    private final Cache<String, AtomicInteger> perClient = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(100_000)
            .build();

    /** One shared key — the whole deployment spends from a single daily purse. */
    private final Cache<String, AtomicInteger> daily = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(24))
            .maximumSize(1)
            .build();

    private final Cache<String, Suggestion> suggestions = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(30))
            .maximumSize(10_000)
            .build();

    PlacesQuotaGuard(PlacesProperties properties) {
        this.properties = properties;
    }

    /** One permission = one Google call. Counts only when granted, so a denied client burns nothing. */
    boolean tryAcquire(String clientKey) {
        AtomicInteger clientCount = perClient.get(clientKey, k -> new AtomicInteger());
        AtomicInteger dailyCount = daily.get("all", k -> new AtomicInteger());
        if (clientCount.get() >= properties.searchesPerMinutePerClient()
                || dailyCount.get() >= properties.dailyBudget()) {
            return false;
        }
        clientCount.incrementAndGet();
        dailyCount.incrementAndGet();
        return true;
    }

    void remember(Suggestion suggestion) {
        suggestions.put(suggestion.placeId(), suggestion);
    }

    Optional<Suggestion> recall(String placeId) {
        return Optional.ofNullable(suggestions.getIfPresent(placeId));
    }
}
