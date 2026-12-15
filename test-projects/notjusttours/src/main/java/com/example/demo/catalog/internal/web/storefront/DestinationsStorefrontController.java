package com.example.demo.catalog.internal.web.storefront;

import com.example.demo.catalog.internal.queries.LiveExcursionQueries;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Public storefront read API for homepage destinations ({@code /api/public/destinations}; unauthenticated — under the
 * {@code /api/public/**} permit-all rule). A destination is a city that has currently-live excursions; the list is
 * most-excursions-first and capped, and each card carries the city's translated name, its country and an optional
 * cover image (resolved from the geography module) plus its live-excursion count.
 *
 * <p>Aggregated + count-only, so — unlike the live-excursion rails — it needs no visitor currency or accommodation
 * context; the same list serves every visitor.
 */
@RestController
@RequestMapping("/api/public/destinations")
class DestinationsStorefrontController {

    private static final int MAX_LIMIT = 24;

    private final LiveExcursionQueries queries;
    private final StorefrontDestinationMapper mapper;

    DestinationsStorefrontController(LiveExcursionQueries queries, StorefrontDestinationMapper mapper) {
        this.queries = queries;
        this.mapper = mapper;
    }

    /** The homepage destinations — cities with the most live excursions first, capped at {@code limit} (max 24). */
    @GetMapping
    List<StorefrontDestinationView> destinations(@RequestParam(defaultValue = "12") int limit) {
        int capped = Math.max(1, Math.min(limit, MAX_LIMIT));
        return mapper.destinations(queries.destinations(capped));
    }

    /** Resolve active cities with retained publication history, including those with no live inventory. */
    @GetMapping("/{slug}")
    StorefrontDestinationView destination(@PathVariable String slug) {
        return mapper.destinations(queries.destinationDirectory()).stream()
                .filter(destination -> destination.slug().equals(slug))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
