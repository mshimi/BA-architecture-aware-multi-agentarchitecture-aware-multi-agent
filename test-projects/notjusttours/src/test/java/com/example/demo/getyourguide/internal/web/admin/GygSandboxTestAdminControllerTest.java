package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.QueryAvailabilityUseCase;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.CategoryRetailPrice;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityUnit;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.external.GygSandboxTestSender;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.GygClientException;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GygSandboxTestAdminControllerTest {
    private final UUID productId = UUID.randomUUID(), optionId = UUID.randomUUID();
    private final SupplierProductId supplierId = new SupplierProductId("gyg-sandbox-test");
    private final LocalDate date = LocalDate.of(2026, 10, 1);
    private final GygProductRepository products = mock(GygProductRepository.class);
    private final QueryAvailabilityUseCase availability = mock(QueryAvailabilityUseCase.class);
    private final GygSandboxTestSender sender = mock(GygSandboxTestSender.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final GygSandboxTestAdminController controller = new GygSandboxTestAdminController(products, availability, sender, json,
            Clock.fixed(Instant.parse("2026-09-21T12:00:00Z"), ZoneOffset.UTC));
    private final String url = "/api/admin/getyourguide/environments/PRODUCTION/products/" + productId + "/options/" + optionId + "/sandbox-tests";

    @Test void previewsAreReadOnlyAndPreserveOffsetMinorUnitsAndZeroInfantPrice() throws Exception {
        prepare(10);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(post(url + "/preview").principal(GygProductAdminControllerTest.admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"2026-10-01\",\"withPrices\":true}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.endpoint").value(GygSandboxTestSender.ENDPOINT))
                .andExpect(jsonPath("$.payload.data.productId").value(supplierId.value()))
                .andExpect(jsonPath("$.payload.data.availabilities.length()").value(1))
                .andExpect(jsonPath("$.payload.data.availabilities[0].dateTime").value("2026-10-01T01:00:00+03:00"))
                .andExpect(jsonPath("$.payload.data.availabilities[0].vacancies").value(10))
                .andExpect(jsonPath("$.payload.data.availabilities[0].cutoffSeconds").value(64800))
                .andExpect(jsonPath("$.payload.data.availabilities[0].currency").value("USD"))
                .andExpect(jsonPath("$.payload.data.availabilities[0].pricesByCategory.retailPrices[0].price").value(7543))
                .andExpect(jsonPath("$.payload.data.availabilities[0].pricesByCategory.retailPrices[1].price").value(0));
        var basic = json.valueToTree(preview(false).payload());
        assertThat(basic.at("/data/availabilities/0/pricesByCategory").isMissingNode()).isTrue();
        assertThat(basic.at("/data/availabilities/0/cutoffSeconds").isMissingNode()).isTrue();
        verifyNoInteractions(sender);
        verify(products, never()).save(any());
    }

    @Test void explicitSendRechecksAvailabilityAndReturnsAcceptedRequest() {
        prepare(10);
        var preview = preview(true);
        var response = controller.send(ChannelEnvironment.PRODUCTION, productId, optionId,
                new GygSandboxTestAdminController.Request(date, true, preview.fingerprint()), GygProductAdminControllerTest.admin());
        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(((GygSandboxTestAdminController.Accepted) response.getBody()).request()).isEqualTo(preview);
        verify(availability, times(2)).execute(any());
        verify(sender).send(eq(supplierId.value()), argThat(slots -> slots.size() == 1 && slots.getFirst().vacancies() == 10
                && slots.getFirst().retailPrices().getFirst().price() == 7543));
    }

    @Test void changedSeatsPricesOrTestTypeCannotSendAnOldPreview() {
        prepare(10);
        var preview = preview(true);
        prepare(9);
        assertThat(send(true, preview.fingerprint()).getStatusCode().value()).isEqualTo(409);
        prepare(10);
        assertThat(send(false, preview.fingerprint()).getStatusCode().value()).isEqualTo(409);
        when(availability.execute(any())).thenReturn(Result.success(new QueryAvailabilityUseCase.Response(supplierId,
                List.of(occurrence(date, 10, "80.00")))));
        assertThat(send(true, preview.fingerprint()).getStatusCode().value()).isEqualTo(409);
        assertThat(send(true, null).getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(sender);
    }

    @Test void missingAndForeignOptionsAndUnpreparedDatesCannotSend() {
        when(products.findById(ChannelEnvironment.PRODUCTION, productId)).thenReturn(Optional.empty());
        assertThat(send(true, "old").getStatusCode().value()).isEqualTo(404);
        prepare(10);
        assertThat(controller.send(ChannelEnvironment.PRODUCTION, productId, UUID.randomUUID(),
                new GygSandboxTestAdminController.Request(date, true, "old"), GygProductAdminControllerTest.admin()).getStatusCode().value()).isEqualTo(404);
        when(availability.execute(any())).thenReturn(Result.success(new QueryAvailabilityUseCase.Response(supplierId, List.of())));
        assertThat(send(true, "old").getStatusCode().value()).isEqualTo(409);
        assertThat(controller.preview(ChannelEnvironment.PRODUCTION, productId, optionId,
                new GygSandboxTestAdminController.Request(date.minusYears(1), true, null), GygProductAdminControllerTest.admin()).getStatusCode().value()).isEqualTo(400);
        verifyNoInteractions(sender);
    }

    @Test void absentAndNonAdminIdentityCannotReadOrSend() {
        var customer = new JwtAuthenticationToken(GygProductAdminControllerTest.admin().getToken(), List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        for (var auth : Arrays.asList(null, customer)) {
            var request = new GygSandboxTestAdminController.Request(date, true, "old");
            assertThatThrownBy(() -> controller.preview(ChannelEnvironment.PRODUCTION, productId, optionId, request, auth)).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.send(ChannelEnvironment.PRODUCTION, productId, optionId, request, auth)).isInstanceOf(AccessDeniedException.class);
        }
        verifyNoInteractions(products, availability, sender);
    }

    @Test void upstreamErrorsAreNotSuccessAndDoNotLeakResponseDetails() {
        prepare(10);
        var preview = preview(false);
        for (int status : List.of(0, 400, 401, 429, 500)) {
            doThrow(new GygClientException(status, "SECRET", "sensitive upstream content")).when(sender).send(anyString(), anyList());
            var response = send(false, preview.fingerprint());
            assertThat(response.getStatusCode().value()).isEqualTo(502);
            assertThat(response.getBody().toString()).doesNotContain("sensitive", "SECRET");
        }
    }

    private org.springframework.http.ResponseEntity<?> send(boolean prices, String fingerprint) {
        return controller.send(ChannelEnvironment.PRODUCTION, productId, optionId,
                new GygSandboxTestAdminController.Request(date, prices, fingerprint), GygProductAdminControllerTest.admin());
    }
    private GygSandboxTestAdminController.Preview preview(boolean prices) {
        return (GygSandboxTestAdminController.Preview) controller.preview(ChannelEnvironment.PRODUCTION, productId, optionId,
                new GygSandboxTestAdminController.Request(date, prices, null), GygProductAdminControllerTest.admin()).getBody();
    }
    private void prepare(int vacancies) {
        var product = mock(GygProduct.class);
        var state = mock(GygProduct.State.class);
        var option = mock(GygOption.State.class);
        when(product.snapshot()).thenReturn(state);
        when(state.options()).thenReturn(List.of(option));
        when(option.id()).thenReturn(optionId);
        when(option.supplierProductId()).thenReturn(supplierId);
        when(products.findById(ChannelEnvironment.PRODUCTION, productId)).thenReturn(Optional.of(product));
        when(availability.execute(any())).thenReturn(Result.success(new QueryAvailabilityUseCase.Response(supplierId,
                List.of(occurrence(date, vacancies, "75.43"), occurrence(date.plusDays(1), 8, "80.00")))));
    }
    private OccurrenceView occurrence(LocalDate day, int vacancies, String adultPrice) {
        return new OccurrenceView(new Departure(day, LocalTime.of(1, 0), ZoneId.of("Africa/Cairo"), ZoneOffset.ofHours(3)),
                Optional.empty(), vacancies > 0, List.of(), Optional.of(Duration.ofHours(18)),
                List.of(new CategoryRetailPrice(TicketCategory.INFANT, Money.zero(Currency.USD), null),
                        new CategoryRetailPrice(TicketCategory.ADULT, Money.of(new BigDecimal(adultPrice), Currency.USD), null)),
                Optional.of(CapacityUnit.PERSON), Optional.of(vacancies), Optional.empty());
    }
}
