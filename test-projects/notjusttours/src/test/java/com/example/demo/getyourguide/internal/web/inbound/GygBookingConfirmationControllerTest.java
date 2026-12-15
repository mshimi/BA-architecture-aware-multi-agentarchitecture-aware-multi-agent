package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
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
class GygBookingConfirmationControllerTest {
    final ConfirmBookingUseCase handler=mock(ConfirmBookingUseCase.class);MockMvc mvc;
    static final String BODY="""
        {"data":{"reservationReference":"reservation","gygBookingReference":"GYG-REF","productId":"option",
        "dateTime":"2026-10-31T04:30:00+02:00","currency":"USD","bookingItems":[{"category":"ADULT","count":2,"retailPrice":12415}],
        "comment":"Meeting point request","language":"en","addonItems":[]}}
        """;
    @BeforeEach void setup(){
        var props=new GygProperties("",null,null,null,null,null,null,null,new GygProperties.Test("/gygtest",null,null),null);
        mvc=MockMvcBuilders.standaloneSetup(new GygBookingConfirmationController(handler,props,ChannelEnvironment.PRODUCTION)).addPlaceholderValue("app.getyourguide.base-path","").addPlaceholderValue("app.getyourguide.test.base-path","/gygtest").setControllerAdvice(new GygInboundExceptionAdvice()).build();
    }
    void success(){var view=mock(BookingView.class);when(view.reference()).thenReturn(new SupplierBookingReference("saved-booking"));when(view.tickets()).thenReturn(List.of(new Ticket(TicketCategory.ADULT,"saved-ticket",TicketCodeType.QR_CODE,null)));when(handler.execute(any())).thenReturn(Result.success(view));}
    @Test void mapsMinorPricesAndPreservesMeetingPointNotesAndLanguage() throws Exception {
        success();mvc.perform(post("/gygtest/1/book/").contentType("application/json").content(BODY)).andExpect(status().isOk()).andExpect(jsonPath("$.data.bookingReference").value("saved-booking")).andExpect(jsonPath("$.data.tickets[0].ticketCode").value("saved-ticket")).andExpect(jsonPath("$.data.tickets[0].ticketCodeType").value("QR_CODE")).andExpect(jsonPath("$.errorCode").doesNotExist());
        verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.SANDBOX && c.suppliedRetailPrice().totalMinor()==24830 && c.suppliedRetailPrice().currency().equals("USD") && c.pickup().orElseThrow().hotelName()==null && c.pickup().orElseThrow().requestedLanguage().equals("en") && c.pickup().orElseThrow().notes().equals("Meeting point request")));
    }
    @Test void groupPriceIsForTheGroupAndEnvironmentComesFromRoute() throws Exception {
        success();mvc.perform(post("/1/book?environment=SANDBOX").contentType("application/json").content(BODY.replace("\"ADULT\",\"count\":2","\"GROUP\",\"count\":1,\"groupSize\":3"))).andExpect(jsonPath("$.data.bookingReference").value("saved-booking"));
        verify(handler).execute(argThat(c->c.environment()==ChannelEnvironment.PRODUCTION && c.suppliedRetailPrice().totalMinor()==12415 && c.participants().lines().getFirst().groupSize()==3));
    }
    @Test void mapsReservationPriceAndOperationalFailures() throws Exception {
        for(var f:Map.of(FailureKind.NOT_FOUND,"INVALID_RESERVATION",FailureKind.RESERVATION_EXPIRED,"INVALID_RESERVATION",FailureKind.REFERENCE_MISMATCH,"INVALID_RESERVATION",FailureKind.INVALID_STATE,"VALIDATION_FAILURE",FailureKind.INTERNAL_FAILURE,"INTERNAL_SYSTEM_FAILURE").entrySet()){
            when(handler.execute(any())).thenReturn(Result.failure(new Failure(f.getKey(),"Rejected",List.of())));
            mvc.perform(post("/gygtest/1/book").contentType("application/json").content(BODY)).andExpect(jsonPath("$.errorCode").value(f.getValue())).andExpect(jsonPath("$.data").doesNotExist());
        }
        when(handler.execute(any())).thenThrow(new IllegalStateException("database failed"));mvc.perform(post("/gygtest/1/book").contentType("application/json").content(BODY)).andExpect(jsonPath("$.errorCode").value("INTERNAL_SYSTEM_FAILURE"));
    }
    @Test void invalidCategoryIncludesProtocolField() throws Exception {
        when(handler.execute(any())).thenReturn(Result.failure(new Failure(FailureKind.INVALID_TICKET_CATEGORY,"Unsupported",List.of(new Issue("CATEGORY","ticketCategory","ADULT")))));
        mvc.perform(post("/gygtest/1/book").contentType("application/json").content(BODY)).andExpect(jsonPath("$.errorCode").value("INVALID_TICKET_CATEGORY")).andExpect(jsonPath("$.ticketCategory").value("ADULT"));
    }
    @Test void rejectsMalformedRequestsBeforeConfirmation() throws Exception {
        for(var body:List.of("{","{}",BODY.replace("12415","-1"),BODY.replace(",\"retailPrice\":12415",""),BODY.replace("ADULT","UNKNOWN")))
            mvc.perform(post("/gygtest/1/book").contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILURE"));
        verifyNoInteractions(handler);
    }
    @Test void foreignCurrencyAndAddonItemsNeverBlockTheBooking() throws Exception {
        success();
        mvc.perform(post("/gygtest/1/book").contentType("application/json").content(BODY.replace("USD","JPY").replace("\"addonItems\":[]","\"addonItems\":[{\"addonType\":\"FOOD\",\"count\":1,\"retailPrice\":500}]")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.bookingReference").value("saved-booking"));
        verify(handler).execute(argThat(c->c.suppliedRetailPrice().currency().equals("JPY") && c.suppliedRetailPrice().totalMinor()==24830 && c.suppliedRetailPrice().lines().size()==1));
    }
}
