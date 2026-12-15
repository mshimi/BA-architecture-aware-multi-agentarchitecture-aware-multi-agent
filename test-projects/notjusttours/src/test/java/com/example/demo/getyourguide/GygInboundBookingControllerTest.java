package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
/** Standard saved-booking cancellation wire contract. */
class GygInboundBookingControllerTest {
    final CancelBookingUseCase handler=mock(CancelBookingUseCase.class);MockMvc mvc;
    static final String BODY="""
        {"data":{"bookingReference":"booking","productId":"option","gygBookingReference":"GYG-ref"}}
        """;
    @BeforeEach void setup(){
        var props=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);
        mvc=MockMvcBuilders.standaloneSetup(new GygBookingController(handler,props,ChannelEnvironment.PRODUCTION)).addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest").setControllerAdvice(new GygInboundExceptionAdvice()).build();
    }
    @Test void firstCancellationReturnsEmptySuccessAndPassesOwnership() throws Exception {
        when(handler.execute(any())).thenReturn(Result.success(new CancelBookingUseCase.Response(new SupplierBookingReference("booking"),BookingState.CONFIRMED,BookingState.CANCELLED)));
        mvc.perform(post("/gygtest/1/cancel-booking/").contentType("application/json").content(BODY)).andExpect(status().isOk()).andExpect(content().json("{\"data\":{}}")).andExpect(jsonPath("$.errorCode").doesNotExist());
        verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.SANDBOX && c.supplierProductId().value().equals("option") && c.gygReferences().bookingReference().equals("GYG-ref") && c.reason().isEmpty()));
    }
    @Test void repeatReturnsPermittedAlreadyCancelledResponse() throws Exception {
        when(handler.execute(any())).thenReturn(Result.success(new CancelBookingUseCase.Response(new SupplierBookingReference("booking"),BookingState.CANCELLED,BookingState.CANCELLED)));
        mvc.perform(post("/gygtest/1/cancel-booking").contentType("application/json").content(BODY)).andExpect(jsonPath("$.errorCode").value("BOOKING_ALREADY_CANCELLED")).andExpect(jsonPath("$.data").doesNotExist());
    }
    @Test void requestedEnvironmentCannotOverrideServerRoute() throws Exception {
        when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.NOT_FOUND,"Unknown",List.of())));
        mvc.perform(post("/1/cancel-booking?environment=SANDBOX").contentType("application/json").content(BODY)).andExpect(jsonPath("$.errorCode").value("INVALID_BOOKING"));verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.PRODUCTION));
    }
    @Test void mapsOwnershipRedemptionPastAndOperationalFailures() throws Exception {
        for(var f:Map.of(FailureKind.REFERENCE_MISMATCH,"INVALID_BOOKING",FailureKind.INVALID_STATE,"INVALID_BOOKING",FailureKind.BOOKING_REDEEMED,"BOOKING_REDEEMED",FailureKind.BOOKING_IN_PAST,"BOOKING_IN_PAST",FailureKind.INVALID_INPUT,"VALIDATION_FAILURE",FailureKind.INTERNAL_FAILURE,"INTERNAL_SYSTEM_FAILURE").entrySet()){
            when(handler.execute(any())).thenReturn(Result.failure(new Failure(f.getKey(),"Rejected",List.of())));mvc.perform(post("/gygtest/1/cancel-booking").contentType("application/json").content(BODY)).andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value(f.getValue())).andExpect(jsonPath("$.data").doesNotExist());
        }
        when(handler.execute(any())).thenThrow(new IllegalStateException("database unavailable"));mvc.perform(post("/gygtest/1/cancel-booking").contentType("application/json").content(BODY)).andExpect(jsonPath("$.errorCode").value("INTERNAL_SYSTEM_FAILURE"));
    }
    @Test void malformedOrMissingReferencesNeverReachCancellation() throws Exception {
        for(var body:List.of("{","{}","{\"data\":{}}",BODY.replace("\"booking\"","\"\""),BODY.replace("\"option\"","null"),BODY.replace("GYG-ref"," ")))
            mvc.perform(post("/gygtest/1/cancel-booking").contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILURE"));
        verifyNoInteractions(handler);
    }
}
