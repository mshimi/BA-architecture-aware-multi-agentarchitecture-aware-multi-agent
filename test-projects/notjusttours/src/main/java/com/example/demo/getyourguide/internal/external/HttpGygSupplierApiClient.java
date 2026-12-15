package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.config.GygProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@link GygSupplierApiClient} over HTTP: Basic auth with the pair GetYourGuide issued us, JSON bodies in their
 * {@code data} envelope, the base URL switched between live and sandbox by configuration. Not configured
 * (no credentials) means every call fails fast with a 0-status {@link GygSupplierApiClient.GygClientException}
 * — nothing leaves the building unsigned.
 */
@Component
class HttpGygSupplierApiClient implements GygSupplierApiClient {

    private static final DateTimeFormatter ISO_WITH_SECONDS = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx");

    private final RestClient http;
    private final boolean configured;

    @Autowired
    HttpGygSupplierApiClient(GygProperties properties) {
        this(client(properties.outbound(), builder()), properties.outbound().configured());
    }

    /** For tests: a ready client. */
    HttpGygSupplierApiClient(RestClient http, boolean configured) {
        this.http = http;
        this.configured = configured;
    }

    static RestClient.Builder builder() {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().requestFactory(requestFactory);
    }

    static RestClient client(GygProperties.Outbound outbound, RestClient.Builder builder) {
        builder.baseUrl(outbound.baseUrl())
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE);
        if (outbound.configured()) {
            builder.defaultHeaders(headers -> headers.setBasicAuth(outbound.username(), outbound.password()));
        }
        return builder.build();
    }

    @Override
    public void notifyAvailabilityUpdate(String productId, List<SlotVacancies> slots) {
        requireConfigured();
        try {
            var response=http.post().uri("/1/notify-availability-update").body(notification(productId, slots)).retrieve().toBodilessEntity();
            if(response.getStatusCode().value()!=202)throw new GygClientException(response.getStatusCode().value(),null,"Availability notification was not accepted");
        }catch(RestClientResponseException failure){throw failure(failure);}
        catch(ResourceAccessException failure){throw new GygClientException(0,null,failure.getMessage());}
    }

    static Map<String, ?> notification(String productId, List<SlotVacancies> slots) {
        var availabilities = slots.stream().map(slot -> new AvailabilityJson(
                ISO_WITH_SECONDS.format(slot.dateTime()), slot.vacancies(),
                slot.openingTimes().isEmpty() ? null : slot.openingTimes().stream()
                        .map(o -> new OpeningTimeJson(o.fromTime(), o.toTime())).toList(),slot.cutoffSeconds(),slot.currency(),
                slot.retailPrices().isEmpty()?null:new PricesJson(slot.retailPrices()))).toList();
        return Map.of("data", new NotifyJson(productId, availabilities));
    }

    @Override
    public void redeemBooking(String gygBookingReference) {
        post("/1/redeem-booking", Map.of("data", Map.of("gygBookingReference", gygBookingReference)));
    }

    @Override
    public void redeemTicket(String ticketCode, String gygBookingReference) {
        post("/1/redeem-ticket", Map.of("data", Map.of("ticketCode", ticketCode, "gygBookingReference", gygBookingReference)));
    }

    @Override
    public void reactivateProduct(String gygOptionId, String externalProductId) {
        requireConfigured();
        try {
            http.patch().uri("/1/products/{optionId}/activate", gygOptionId)
                    .body(Map.of("data", Map.of("externalProductId", externalProductId)))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw failure(ex);
        } catch (ResourceAccessException ex) {
            throw new GygClientException(0, null, ex.getMessage());
        }
    }

    private void post(String path, Object body) {
        requireConfigured();
        try {
            http.post().uri(path).body(body).retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw failure(ex);
        } catch (ResourceAccessException ex) {
            throw new GygClientException(0, null, ex.getMessage());
        }
    }

    private void requireConfigured() {
        if (!configured) {
            throw new GygClientException(0, null, "outbound credentials for GetYourGuide are not configured");
        }
    }

    private static GygClientException failure(RestClientResponseException ex) {
        ErrorJson error = null;
        try {
            error = ex.getResponseBodyAs(ErrorJson.class);
        } catch (RuntimeException ignored) {
            // not their JSON envelope — keep the status and the raw text
        }
        return new GygClientException(ex.getStatusCode().value(),
                error == null ? null : error.errorCode(),
                error == null || error.errorMessage() == null ? ex.getResponseBodyAsString() : error.errorMessage());
    }

    record NotifyJson(String productId, List<AvailabilityJson> availabilities) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record AvailabilityJson(String dateTime, int vacancies, List<OpeningTimeJson> openingTimes,Long cutoffSeconds,String currency,PricesJson pricesByCategory) {
    }

    record PricesJson(List<RetailPrice> retailPrices){}

    record OpeningTimeJson(String fromTime, String toTime) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorJson(String errorCode, String errorMessage) {
    }
}
