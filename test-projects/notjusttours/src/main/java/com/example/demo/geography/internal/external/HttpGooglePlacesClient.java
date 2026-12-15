package com.example.demo.geography.internal.external;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link GooglePlacesClient} over the Places API (New) REST surface. Interactive-path posture: tight
 * timeouts, NO retries (a second of extra latency in a type-ahead is worse than a missed fallback),
 * and every failure — timeout, 4xx, 5xx, malformed body — collapses to an empty result with one WARN
 * line. The autocomplete deliberately sends no type filter: an invalid {@code includedPrimaryTypes}
 * value would 400 silently forever, while the bounds restriction plus the query text already keep the
 * suggestions on-topic; the type is decided by {@code GooglePlaceTypes} at adoption instead.
 */
@Component
class HttpGooglePlacesClient implements GooglePlacesClient {

    private static final Logger log = LoggerFactory.getLogger(HttpGooglePlacesClient.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);
    /** Essentials-tier fields only — widening this mask moves the call into a pricier SKU. */
    private static final String DETAILS_FIELD_MASK = "id,location,types,formattedAddress";

    private final RestClient http;
    private final boolean configured;

    @org.springframework.beans.factory.annotation.Autowired
    HttpGooglePlacesClient(PlacesProperties properties) {
        this(client(properties), properties.configured());
    }

    /** For tests: a ready client (e.g. bound to a mock server) and an explicit configured flag. */
    HttpGooglePlacesClient(RestClient http, boolean configured) {
        this.http = http;
        this.configured = configured;
    }

    private static RestClient client(PlacesProperties properties) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("X-Goog-Api-Key", properties.apiKey())
                .build();
    }

    @Override
    public boolean configured() {
        return configured;
    }

    @Override
    public List<Suggestion> autocomplete(String input, PlaceBounds bounds) {
        if (!configured) {
            return List.of();
        }
        try {
            AutocompleteResponse response = http.post()
                    .uri("/v1/places:autocomplete")
                    .body(new AutocompleteRequest(input, LocationRestriction.of(bounds)))
                    .retrieve()
                    .body(AutocompleteResponse.class);
            if (response == null || response.suggestions() == null) {
                return List.of();
            }
            return response.suggestions().stream()
                    .map(SuggestionWrapper::placePrediction)
                    .filter(p -> p != null && p.placeId() != null && p.text(true) != null)
                    .map(p -> new Suggestion(p.placeId(), p.text(true), p.text(false),
                            p.types() == null ? List.of() : p.types()))
                    .toList();
        } catch (RuntimeException e) {
            // RuntimeException, not just RestClientException: an IllegalArgumentException from header
            // validation once escaped here, bubbled to the app-wide IAE→400 advice, and echoed its
            // message — WITH the api key in it — into the public response. Nothing thrown past this
            // line may ever carry a secret.
            log.warn("Places autocomplete failed — answering from the database alone: {}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public Optional<PlaceDetails> details(String placeId) {
        if (!configured) {
            return Optional.empty();
        }
        try {
            DetailsResponse response = http.get()
                    .uri("/v1/places/{id}", placeId)
                    .header("X-Goog-FieldMask", DETAILS_FIELD_MASK)
                    .retrieve()
                    .body(DetailsResponse.class);
            if (response == null || response.location() == null) {
                return Optional.empty();
            }
            return Optional.of(new PlaceDetails(
                    response.id() != null ? response.id() : placeId,
                    response.location().latitude(), response.location().longitude(),
                    response.types() == null ? List.of() : response.types(),
                    response.formattedAddress()));
        } catch (RuntimeException e) {
            // same breadth as autocomplete — see the note there
            log.warn("Places details failed for {}: {}", placeId, e.getMessage());
            return Optional.empty();
        }
    }

    // ---- wire shapes (requests omit nulls; responses ignore everything we did not ask about) ----

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AutocompleteRequest(String input, LocationRestriction locationRestriction) {
    }

    record LocationRestriction(Rectangle rectangle) {
        static LocationRestriction of(PlaceBounds b) {
            return new LocationRestriction(new Rectangle(
                    new LatLng(b.latMin(), b.lngMin()), new LatLng(b.latMax(), b.lngMax())));
        }
    }

    record Rectangle(LatLng low, LatLng high) {
    }

    record LatLng(double latitude, double longitude) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record AutocompleteResponse(@Nullable List<SuggestionWrapper> suggestions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SuggestionWrapper(@Nullable PlacePrediction placePrediction) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PlacePrediction(@Nullable String placeId, @Nullable StructuredFormat structuredFormat,
                           @Nullable List<String> types) {

        @Nullable String text(boolean main) {
            if (structuredFormat == null) {
                return null;
            }
            Text text = main ? structuredFormat.mainText() : structuredFormat.secondaryText();
            return text == null ? null : text.text();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StructuredFormat(@Nullable Text mainText, @Nullable Text secondaryText) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Text(@Nullable String text) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DetailsResponse(@Nullable String id, @Nullable LatLngResponse location,
                           @Nullable List<String> types, @Nullable String formattedAddress) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LatLngResponse(double latitude, double longitude) {
    }
}
