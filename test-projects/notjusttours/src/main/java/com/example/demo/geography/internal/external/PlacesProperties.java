package com.example.demo.geography.internal.external;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Google Places lookup configuration ({@code geography.places.*}). A blank {@link #apiKey} switches the
 * whole Google path OFF — the place search silently answers from the database alone, which is also the
 * end state this feature drives toward: every adopted place is one fewer future Google call. Following
 * the house convention (MediaStorageProperties), nonsense limits fail at startup, not at runtime.
 */
@ConfigurationProperties("geography.places")
public record PlacesProperties(
        /** The backend Places API key (Secret Manager in prod). Blank = Google lookup disabled. */
        @DefaultValue("") String apiKey,
        @DefaultValue("https://places.googleapis.com") String baseUrl,
        /** Fewer DB hits than this and the search reaches for Google. */
        @DefaultValue("3") int minDbResults,
        /** Google-touching searches allowed per client (IP) per minute; beyond it the search degrades to DB-only. */
        @DefaultValue("10") int searchesPerMinutePerClient,
        /** Google calls allowed per day across ALL clients — the hard cost brake. */
        @DefaultValue("500") int dailyBudget) {

    public PlacesProperties {
        // A secret that crossed a Windows pipe can arrive wearing a UTF-8 BOM and a CRLF — exactly
        // what broke prod on 2026-08-25 (illegal header value, and the header text leaked into the
        // 400 body). Scrub here so no deployment mistake can ever reach a request header.
        apiKey = apiKey == null ? "" : apiKey.replace("\uFEFF", "").strip();
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("geography.places.base-url must not be blank");
        }
        if (baseUrl.endsWith("/")) {
            throw new IllegalArgumentException("geography.places.base-url must not end with a slash");
        }
        if (minDbResults < 1 || searchesPerMinutePerClient < 1 || dailyBudget < 1) {
            throw new IllegalArgumentException("geography.places limits must all be at least 1");
        }
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
