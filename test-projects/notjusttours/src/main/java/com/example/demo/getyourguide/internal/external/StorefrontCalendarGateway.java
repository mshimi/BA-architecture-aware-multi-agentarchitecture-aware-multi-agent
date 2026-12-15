package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.config.GygProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * {@link ExcursionCalendarGateway} over the storefront's PUBLIC HTTP API alone — the sandbox rule made
 * literal: this module imports no other module, so even "is it live, and what is its slug" is answered the
 * way any outside client would answer it, from {@code GET /api/public/sitemap} (the live slugs) and
 * {@code GET /api/public/live-excursions/{slug}} (id + type), fetched over loopback from this very service.
 *
 * <p>Resolution is cached: slug → (id, type) is remembered once learned (both are stable for a live product),
 * and the sitemap's slug set is re-fetched at most every {@link #SITEMAP_TTL} — liveness is exactly
 * "the sitemap lists it". A product going dead between reads is caught anyway: the calendar fetch 404s and
 * the caller sees an empty answer. Departures come from the public rate calendar
 * ({@code /calendar?from&to}), chunked at the endpoint's three-month cap. Prices on the calendar are ignored
 * (storefront retail in the visitor's currency, not GetYourGuide's).
 */
@Component
class StorefrontCalendarGateway implements ExcursionCalendarGateway {

    static final int MAX_MONTHS_PER_CALL = 3;
    static final Duration SITEMAP_TTL = Duration.ofSeconds(30);

    private final RestClient http;
    private final Clock clock;

    private final Map<String, Resolved> bySlug = new ConcurrentHashMap<>();
    private volatile SitemapCache sitemap = new SitemapCache(List.of(), Instant.MIN);

    @Autowired
    StorefrontCalendarGateway(GygProperties properties, Clock clock) {
        this(loopbackClient(properties), clock);
    }

    /** For tests: a ready client (e.g. one bound to a {@code MockRestServiceServer}). */
    StorefrontCalendarGateway(RestClient http, Clock clock) {
        this.http = http;
        this.clock = clock;
    }

    private static RestClient loopbackClient(GygProperties properties) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(8));
        return RestClient.builder()
                .baseUrl(properties.catalog().baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public Optional<LiveExcursion> liveExcursion(UUID excursionId) {
        List<String> liveSlugs = liveSlugs();
        // known mapping first — one map scan, no HTTP beyond the (cached) sitemap
        for (var entry : bySlug.entrySet()) {
            if (entry.getValue().excursionId().equals(excursionId) && liveSlugs.contains(entry.getKey())) {
                return Optional.of(new LiveExcursion(excursionId, entry.getKey(), entry.getValue().isPrivate()));
            }
        }
        // learn unknown slugs until the id shows up
        for (String slug : liveSlugs) {
            if (bySlug.containsKey(slug)) {
                continue;
            }
            Resolved resolved = fetchDetail(slug);
            if (resolved == null) {
                continue; // went dead between the sitemap read and now
            }
            bySlug.put(slug, resolved);
            if (resolved.excursionId().equals(excursionId)) {
                return Optional.of(new LiveExcursion(excursionId, slug, resolved.isPrivate()));
            }
        }
        return Optional.empty();
    }

    @Override
    public List<Day> departures(String slug, LocalDate from, LocalDate to) {
        var days = new ArrayList<Day>();
        var cursor = from;
        while (!cursor.isAfter(to)) {
            var chunkEnd = cursor.plusMonths(MAX_MONTHS_PER_CALL);
            if (chunkEnd.isAfter(to)) {
                chunkEnd = to;
            }
            var calendar = fetch(slug, cursor, chunkEnd);
            if (calendar == null) {
                return List.of();
            }
            for (var day : calendar.days()) {
                days.add(new Day(day.date(), day.departures().stream()
                        .map(dep -> new Departure(dep.startTime(), "AVAILABLE".equals(dep.status()), dep.seats()))
                        .toList()));
            }
            cursor = chunkEnd.plusDays(1);
        }
        return List.copyOf(days);
    }

    private List<String> liveSlugs() {
        SitemapCache cached = sitemap;
        Instant now = clock.instant();
        if (cached.fetchedAt().plus(SITEMAP_TTL).isAfter(now)) {
            return cached.slugs();
        }
        SitemapJson feed = http.get().uri("/api/public/sitemap").retrieve().body(SitemapJson.class);
        List<String> slugs = feed == null ? List.of()
                : feed.excursions().stream().map(SitemapEntryJson::slug).toList();
        sitemap = new SitemapCache(slugs, now);
        return slugs;
    }

    private Resolved fetchDetail(String slug) {
        try {
            DetailJson detail = http.get()
                    .uri("/api/public/live-excursions/{slug}", slug)
                    .retrieve()
                    .body(DetailJson.class);
            return detail == null || detail.id() == null ? null
                    : new Resolved(detail.id(), "PRIVATE".equals(detail.type()));
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                return null;
            }
            throw ex;
        }
    }

    private CalendarJson fetch(String slug, LocalDate from, LocalDate to) {
        try {
            return http.get()
                    .uri(uri -> uri.path("/api/public/live-excursions/{slug}/calendar")
                            .queryParam("from", from).queryParam("to", to).build(slug))
                    .retrieve()
                    .body(CalendarJson.class);
        } catch (HttpClientErrorException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                return null; // not live any more between the sitemap read and this call
            }
            throw ex;
        }
    }

    private record Resolved(UUID excursionId, boolean isPrivate) {
    }

    private record SitemapCache(List<String> slugs, Instant fetchedAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SitemapJson(List<SitemapEntryJson> excursions) {
        SitemapJson {
            excursions = excursions == null ? List.of() : excursions;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SitemapEntryJson(String slug) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DetailJson(UUID id, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CalendarJson(List<DayJson> days) {
        CalendarJson {
            days = days == null ? List.of() : days;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DayJson(LocalDate date, List<DepartureJson> departures) {
        DayJson {
            departures = departures == null ? List.of() : departures;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DepartureJson(String startTime, String status, Integer seats) {
    }
}
