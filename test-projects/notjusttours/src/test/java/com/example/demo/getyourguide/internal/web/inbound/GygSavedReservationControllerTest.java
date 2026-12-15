package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GygSavedReservationControllerTest {
    final ReserveDepartureUseCase handler=mock(ReserveDepartureUseCase.class);
    MockMvc mvc;
    static final String BODY="""
        {"data":{"productId":"saved-option","dateTime":"2026-10-31T04:30:00+02:00",
        "bookingItems":[{"category":"ADULT"}],"gygBookingReference":"GYG-REF","gygActivityReference":"123"}}
        """;
    @BeforeEach void setup(){
        var properties=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);
        mvc=MockMvcBuilders.standaloneSetup(new GygReservationController(handler,properties,ChannelEnvironment.PRODUCTION))
            .addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest")
            .setControllerAdvice(new GygInboundExceptionAdvice()).build();
    }
    @Test void returnsOnlyPersistedReferenceAndOffsetExpiryAndUsesSandbox() throws Exception {
        when(handler.execute(any())).thenReturn(Result.success(new ReservationView(UUID.randomUUID(),0,ChannelEnvironment.SANDBOX,
            new SupplierReservationReference("NJT-R-saved"),null,null,null,null,null,ReservationState.HELD,
            Instant.parse("2026-09-13T10:00:00Z"),Instant.parse("2026-09-13T11:00:00Z"))));
        mvc.perform(post("/gygtest/1/reserve/").contentType("application/json").content(BODY))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.reservationReference").value("NJT-R-saved"))
            .andExpect(jsonPath("$.data.reservationExpiration").value("2026-09-13T11:00:00+00:00"))
            .andExpect(jsonPath("$.errorCode").doesNotExist()).andExpect(jsonPath("$.error").doesNotExist());
        verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.SANDBOX && c.participants().lines().getFirst().count()==1));
    }
    @Test void primaryRootUsesProductionRegardlessOfQueryParameter() throws Exception {
        when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.NOT_FOUND,"Unknown option",List.of())));
        mvc.perform(post("/1/reserve?environment=SANDBOX").contentType("application/json").content(BODY))
            .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("INVALID_PRODUCT"));
        verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.PRODUCTION));
    }
    @Test void returnsCategoryAndParticipantErrorDetails() throws Exception {
        when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.INVALID_TICKET_CATEGORY,"Not sold",List.of(new Issue("CATEGORY","ticketCategory","YOUTH")))));
        mvc.perform(post("/1/reserve").contentType("application/json").content(BODY))
            .andExpect(jsonPath("$.errorCode").value("INVALID_TICKET_CATEGORY")).andExpect(jsonPath("$.ticketCategory").value("YOUTH"));
        for(boolean group:List.of(false,true)){
            var issues=new ArrayList<Issue>(List.of(new Issue("BOUND","participants.minimum","1"),new Issue("BOUND","participants.maximum","4")));
            if(group)issues.add(new Issue("BOUND","groups.maximum","1"));
            when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.INVALID_PARTICIPANTS_CONFIGURATION,"Outside bounds",issues)));
            var result=mvc.perform(post("/1/reserve").contentType("application/json").content(BODY))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARTICIPANTS_CONFIGURATION"))
                .andExpect(jsonPath("$.participantsConfiguration.min").value(1)).andExpect(jsonPath("$.participantsConfiguration.max").value(4));
            if(group)result.andExpect(jsonPath("$.groupConfiguration.max").value(1));else result.andExpect(jsonPath("$.groupConfiguration").doesNotExist());
        }
    }
    @Test void distinguishesInsufficientCapacityFromPreparationOrSystemFailure() throws Exception {
        for(var failure:Map.of(FailureKind.INSUFFICIENT_CAPACITY,"NO_AVAILABILITY",FailureKind.UNSUPPORTED_DEPARTURE,"NO_AVAILABILITY",
                FailureKind.PRICE_UNAVAILABLE,"INTERNAL_SYSTEM_FAILURE",FailureKind.NOT_READY,"INTERNAL_SYSTEM_FAILURE").entrySet()){
            when(handler.execute(any())).thenReturn(Result.failure(new Failure(failure.getKey(),"Failure",List.of())));
            mvc.perform(post("/1/reserve").contentType("application/json").content(BODY)).andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value(failure.getValue())).andExpect(jsonPath("$.data").doesNotExist());
        }
    }
    @Test void malformedBodiesAndItemsAreProtocolValidationErrors() throws Exception {
        for(var body:List.of("{}","{","{\"data\":{}}",BODY.replace("[{\"category\":\"ADULT\"}]","[null]"),BODY.replace("ADULT","UNKNOWN"),BODY.replace("2026-10-31T04:30:00+02:00","tomorrow")))
            mvc.perform(post("/gygtest/1/reserve").contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILURE"));
        verifyNoInteractions(handler);
    }
}
