package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.Result;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GygReservationCancellationControllerTest {
    final ReleaseReservationUseCase handler=mock(ReleaseReservationUseCase.class);
    MockMvc mvc;
    static final String BODY="""
        {"data":{"reservationReference":"NJT-R-saved","gygBookingReference":"GYG-REF"}}
        """;
    @BeforeEach void setup(){
        var properties=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);
        mvc=MockMvcBuilders.standaloneSetup(new GygReservationCancellationController(handler,properties,ChannelEnvironment.PRODUCTION))
                .addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest")
                .setControllerAdvice(new GygInboundExceptionAdvice()).build();
    }
    @Test void releaseAndRepeatsReturnAnEmptySuccessWithoutProductId() throws Exception {
        for(var state:List.of(ReservationState.HELD,ReservationState.RELEASED,ReservationState.EXPIRED)){
            when(handler.execute(any())).thenReturn(Result.success(new ReleaseReservationUseCase.Response(new SupplierReservationReference("NJT-R-saved"),state,ReservationState.RELEASED)));
            mvc.perform(post("/gygtest/1/cancel-reservation/").contentType("application/json").content(BODY))
                    .andExpect(status().isOk()).andExpect(content().json("{\"data\":{}}"))
                    .andExpect(jsonPath("$.errorCode").doesNotExist()).andExpect(jsonPath("$.error").doesNotExist());
        }
        verify(handler,times(3)).execute(argThat(c->c.environment()==ChannelEnvironment.SANDBOX && c.supplierProductId()==null
                && c.gygReferences().activityReference()==null && c.gygReferences().bookingReference().equals("GYG-REF")));
    }
    @Test void unknownReferenceIsAQuietNoOpInTheSelectedEnvironment() throws Exception {
        when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.NOT_FOUND,"Not found",List.of())));
        mvc.perform(post("/1/cancel-reservation?environment=SANDBOX").contentType("application/json").content(BODY))
                .andExpect(status().isOk()).andExpect(content().json("{\"data\":{}}"));
        verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.PRODUCTION));
    }
    @Test void optionalActivityIsPassedForOwnershipChecking() throws Exception {
        when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.REFERENCE_MISMATCH,"Wrong activity",List.of())));
        mvc.perform(post("/gygtest/1/cancel-reservation").contentType("application/json").content(BODY.replace("\"GYG-REF\"","\"GYG-REF\",\"gygActivityReference\":\"456\"")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("INVALID_RESERVATION"));
        verify(handler).execute(argThat(c->"456".equals(c.gygReferences().activityReference())));
    }
    @Test void mismatchedConsumedAndOperationalFailuresAreNotAcknowledgedAsSuccess() throws Exception {
        for(var failure:Map.of(FailureKind.REFERENCE_MISMATCH,"INVALID_RESERVATION",FailureKind.INVALID_STATE,"INVALID_RESERVATION",
                FailureKind.INVALID_INPUT,"VALIDATION_FAILURE",FailureKind.INTERNAL_FAILURE,"INTERNAL_SYSTEM_FAILURE").entrySet()){
            when(handler.execute(any())).thenReturn(Result.failure(new Failure(failure.getKey(),"Rejected",List.of())));
            mvc.perform(post("/gygtest/1/cancel-reservation").contentType("application/json").content(BODY))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value(failure.getValue()))
                    .andExpect(jsonPath("$.data").doesNotExist());
        }
        when(handler.execute(any())).thenThrow(new IllegalStateException("Database write failed"));
        mvc.perform(post("/gygtest/1/cancel-reservation").contentType("application/json").content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("INTERNAL_SYSTEM_FAILURE"));
    }
    @Test void malformedBodiesAndMissingReferencesReturnProtocolValidationErrors() throws Exception {
        for(var body:List.of("{","{}","{\"data\":{}}",BODY.replace("NJT-R-saved",""),BODY.replace("GYG-REF"," ")))
            mvc.perform(post("/gygtest/1/cancel-reservation").contentType("application/json").content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILURE"));
        verifyNoInteractions(handler);
    }
}
