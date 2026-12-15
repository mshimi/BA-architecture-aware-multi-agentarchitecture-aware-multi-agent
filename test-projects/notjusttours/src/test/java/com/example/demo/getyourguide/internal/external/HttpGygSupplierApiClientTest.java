package com.example.demo.getyourguide.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** The outbound client speaks GetYourGuide's shapes and turns their refusals into typed failures. */
class HttpGygSupplierApiClientTest {

    private final RestClient.Builder builder = RestClient.builder()
            .baseUrl("https://supplier-api.getyourguide.com/sandbox")
            .defaultHeaders(h -> h.setBasicAuth("NotJustTours", "secret"));
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final HttpGygSupplierApiClient client = new HttpGygSupplierApiClient(builder.build(), true);

    @Test
    void pushesAvailabilityInTheirEnvelope() {
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/notify-availability-update"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Basic Tm90SnVzdFRvdXJzOnNlY3JldA=="))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.productId").value("p1"))
                .andExpect(jsonPath("$.data.availabilities[0].dateTime").value("2026-09-10T07:00:00+03:00"))
                .andExpect(jsonPath("$.data.availabilities[0].vacancies").value(0))
                .andExpect(jsonPath("$.data.availabilities[0].openingTimes").doesNotExist())
                .andExpect(jsonPath("$.data.availabilities[0].pricesByCategory").doesNotExist())
                .andExpect(jsonPath("$.data.availabilities[1].vacancies").value(12))
                .andExpect(jsonPath("$.data.availabilities[1].openingTimes[0].fromTime").value("09:00"))
                .andRespond(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"data\":{\"message\":\"2 availabilities accepted for update.\"}}"));

        client.notifyAvailabilityUpdate("p1", List.of(
                new GygSupplierApiClient.SlotVacancies(OffsetDateTime.parse("2026-09-10T07:00:00+03:00"), 0),
                new GygSupplierApiClient.SlotVacancies(OffsetDateTime.parse("2026-09-11T00:00:00+03:00"), 12,
                        List.of(new GygSupplierApiClient.OpeningTime("09:00", "17:00")))));
        server.verify();
    }

    @Test void sendsPriceAndCutoffFieldsWhenPrepared(){
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/notify-availability-update"))
            .andExpect(jsonPath("$.data.availabilities[0].cutoffSeconds").value(86400))
            .andExpect(jsonPath("$.data.availabilities[0].currency").value("EUR"))
            .andExpect(jsonPath("$.data.availabilities[0].pricesByCategory.retailPrices[0].category").value("ADULT"))
            .andExpect(jsonPath("$.data.availabilities[0].pricesByCategory.retailPrices[0].price").value(12345))
            .andRespond(withStatus(HttpStatus.ACCEPTED));
        client.notifyAvailabilityUpdate("p1",List.of(new GygSupplierApiClient.SlotVacancies(OffsetDateTime.parse("2026-10-01T09:00:00+02:00"),5,List.of(),86400L,"EUR",List.of(new GygSupplierApiClient.RetailPrice("ADULT",12345)))));
        server.verify();
    }
    @Test
    void redeemsAndReactivates() {
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/redeem-booking"))
                .andExpect(jsonPath("$.data.gygBookingReference").value("GYG123"))
                .andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/redeem-ticket"))
                .andExpect(jsonPath("$.data.ticketCode").value("NJT-X-1"))
                .andRespond(withSuccess("{\"success\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/products/4711/activate"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(jsonPath("$.data.externalProductId").value("p1"))
                .andRespond(withSuccess("{\"data\":{\"message\":\"ok\"}}", MediaType.APPLICATION_JSON));

        client.redeemBooking("GYG123");
        client.redeemTicket("NJT-X-1", "GYG123");
        client.reactivateProduct("4711", "p1");
        server.verify();
    }

    @Test
    void theirRefusalsBecomeTypedFailures() {
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/notify-availability-update"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"errorCode\":\"INVALID_PRODUCT\",\"errorMessage\":\"unknown product\"}"));
        server.expect(requestTo("https://supplier-api.getyourguide.com/sandbox/1/notify-availability-update"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.notifyAvailabilityUpdate("p1", List.of()))
                .isInstanceOfSatisfying(GygSupplierApiClient.GygClientException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(400);
                    assertThat(ex.invalidProduct()).isTrue();
                    assertThat(ex.getMessage()).contains("unknown product");
                });
        assertThatThrownBy(() -> client.notifyAvailabilityUpdate("p1", List.of()))
                .isInstanceOfSatisfying(GygSupplierApiClient.GygClientException.class,
                        ex -> assertThat(ex.rateLimited()).isTrue());

        var unconfigured = new HttpGygSupplierApiClient(builder.build(), false);
        assertThatThrownBy(() -> unconfigured.redeemBooking("x"))
                .isInstanceOfSatisfying(GygSupplierApiClient.GygClientException.class,
                        ex -> assertThat(ex.status()).isZero());
    }
}
