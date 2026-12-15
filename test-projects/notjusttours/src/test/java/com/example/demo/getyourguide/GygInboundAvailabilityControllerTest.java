package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.money.Currency;
import java.time.*;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Actual supplier adapter and exception envelope, independent of certification fixtures. */
class GygInboundAvailabilityControllerTest {
    final QueryAvailabilityUseCase query=mock(QueryAvailabilityUseCase.class);
    MockMvc mvc;
    @BeforeEach void setup(){
        var properties=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);
        mvc=MockMvcBuilders.standaloneSetup(new GygAvailabilityController(query,properties,ChannelEnvironment.PRODUCTION))
            .addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest")
            .setControllerAdvice(new GygInboundExceptionAdvice()).build();
    }
    static OccurrenceView row(int vacancies,TicketCategory category){return new OccurrenceView(
        new Departure(LocalDate.of(2026,9,16),LocalTime.of(9,0),ZoneId.of("Africa/Cairo"),ZoneOffset.ofHours(3)),Optional.empty(),vacancies>0,List.of(),Optional.of(Duration.ofHours(24)),
        List.of(new CategoryRetailPrice(category,new Money(new BigDecimal("345.72"),Currency.EUR),null)),Optional.of(category==TicketCategory.GROUP?CapacityUnit.GROUP:CapacityUnit.PERSON),Optional.of(vacancies),Optional.empty());}
    @Test void echoesOneOptionIdFormatsSecondsAndKeepsZeroVacancies() throws Exception {
        when(query.execute(any())).thenReturn(Result.success(new QueryAvailabilityUseCase.Response(new SupplierProductId("saved-option"),List.of(row(0,TicketCategory.GROUP)))));
        mvc.perform(get("/gygtest/1/get-availabilities/").param("productId","saved-option").param("fromDateTime","2026-09-16T00:00:00+03:00").param("toDateTime","2026-09-16T23:59:59+03:00"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.error").doesNotExist()).andExpect(jsonPath("$.errorCode").doesNotExist()).andExpect(jsonPath("$.data.availabilities.length()").value(1))
            .andExpect(jsonPath("$.data.availabilities[0].productId").value("saved-option"))
            .andExpect(jsonPath("$.data.availabilities[0].dateTime").value("2026-09-16T09:00:00+03:00"))
            .andExpect(jsonPath("$.data.availabilities[0].vacancies").value(0))
            .andExpect(jsonPath("$.data.availabilities[0].cutoffSeconds").value(86400))
            .andExpect(jsonPath("$.data.availabilities[0].pricesByCategory.retailPrices[0].price").value(34572));
        verify(query).execute(argThat(q->q.environment()==ChannelEnvironment.SANDBOX));
    }
    @Test void primaryRouteUsesProductionAndCannotBeChangedByAQueryParameter() throws Exception {
        when(query.execute(any())).thenReturn(Result.success(new QueryAvailabilityUseCase.Response(new SupplierProductId("saved-option"),List.of())));
        mvc.perform(get("/1/get-availabilities").param("environment","SANDBOX").param("productId","saved-option").param("fromDateTime","2026-09-16T00:00:00Z").param("toDateTime","2026-09-16T23:59:59Z"))
            .andExpect(jsonPath("$.data.availabilities").isEmpty());
        verify(query).execute(argThat(q->q.environment()==ChannelEnvironment.PRODUCTION));
    }
    @Test void distinguishesUnknownOptionSourceFailureAndMalformedRequest() throws Exception {
        for(var pair:Map.of(FailureKind.NOT_FOUND,"INVALID_PRODUCT",FailureKind.PRICE_UNAVAILABLE,"INTERNAL_SYSTEM_FAILURE",FailureKind.INVALID_INPUT,"VALIDATION_FAILURE").entrySet()){
            when(query.execute(any())).thenReturn(Result.failure(new Failure(pair.getKey(),"Unavailable",List.of())));
            mvc.perform(get("/1/get-availabilities").param("productId","unknown").param("fromDateTime","2026-09-16T00:00:00Z").param("toDateTime","2026-09-16T23:59:59Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value(pair.getValue())).andExpect(jsonPath("$.data").doesNotExist()).andExpect(jsonPath("$.error").doesNotExist());
        }
        mvc.perform(get("/1/get-availabilities").param("productId","unknown")).andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILURE"));
    }
}
