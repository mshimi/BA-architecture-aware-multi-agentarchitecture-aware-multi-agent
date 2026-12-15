package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.web.inbound.request.*;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

/** Supplier reservation adapter. Resolves the environment exactly like get-availabilities;
 * protocol DTOs stay here while capacity, prices and retries belong to the use case. */
@RestController
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
public class GygReservationController {
    private final ReserveDepartureUseCase reservations;
    private final GygProperties properties;
    private final ChannelEnvironment environment;

    public GygReservationController(ReserveDepartureUseCase reservations, GygProperties properties,
            @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment) {
        this.reservations=reservations; this.properties=properties; this.environment=environment;
    }

    @PostMapping({"/reserve", "/reserve/"})
    public GygResponse reserve(@RequestBody ReserveRequest request, HttpServletRequest http) {
        var data=GygRequestParser.requireData(request.getData());
        var id=new SupplierProductId(GygRequestParser.requireText(data.getProductId(),"productId"));
        var start=GygRequestParser.parseDateTime(data.getDateTime(),"dateTime");
        var items=data.getBookingItems();
        if (items==null || items.isEmpty() || items.size()>100) throw new IllegalArgumentException("Provide 1–100 booking items");
        var party=new ParticipantConfiguration(items.stream().map(item -> {
            if (item==null) throw new IllegalArgumentException("Booking item cannot be null");
            return new ParticipantLine(TicketCategory.valueOf(GygRequestParser.requireText(item.getCategory(),"category")),
                    item.getCount()==null?1:item.getCount(),item.getGroupSize());
        }).toList());
        boolean test=!properties.test().basePath().equals(properties.basePath())
                && http.getRequestURI().substring(http.getContextPath().length()).startsWith(properties.test().basePath()+"/1/");
        var command=new ReserveDepartureUseCase.Command(test?ChannelEnvironment.SANDBOX:environment,id,
                new Departure(start.toLocalDate(),start.toLocalTime(),start.getOffset(),start.getOffset()),party,
                new GygReferences(GygRequestParser.requireText(data.getGygBookingReference(),"gygBookingReference"),data.getGygActivityReference()));
        return reservations.execute(command).fold(
                held -> GygResponse.ok(new ReservedResponse(held.reference().value(),GygRequestParser.format(held.expiresAt().atOffset(ZoneOffset.UTC)))),
                GygReservationController::failure);
    }

    private static GygResponse failure(Failure failure) {
        var code=switch(failure.kind()) {
            case NOT_FOUND -> GygErrorCode.INVALID_PRODUCT;
            case INVALID_TICKET_CATEGORY -> GygErrorCode.INVALID_TICKET_CATEGORY;
            case INVALID_PARTICIPANTS_CONFIGURATION -> GygErrorCode.INVALID_PARTICIPANTS_CONFIGURATION;
            case INSUFFICIENT_CAPACITY, UNSUPPORTED_DEPARTURE, CUTOFF_REACHED, INELIGIBLE -> GygErrorCode.NO_AVAILABILITY;
            case INVALID_INPUT, INVALID_STATE, REFERENCE_MISMATCH -> GygErrorCode.VALIDATION_FAILURE;
            default -> GygErrorCode.INTERNAL_SYSTEM_FAILURE;
        };
        Map<String,Object> extras=new LinkedHashMap<>();
        if (failure.kind()==FailureKind.INVALID_TICKET_CATEGORY) extras.put("ticketCategory",value(failure,"ticketCategory"));
        if (failure.kind()==FailureKind.INVALID_PARTICIPANTS_CONFIGURATION) {
            Map<String,Object> participants=new LinkedHashMap<>();
            participants.put("min",Integer.valueOf(value(failure,"participants.minimum")));
            String max=value(failure,"participants.maximum");
            participants.put("max","null".equals(max)?null:Integer.valueOf(max));
            extras.put("participantsConfiguration",participants);
            String groups=value(failure,"groups.maximum");
            if (groups!=null) extras.put("groupConfiguration",Map.of("max",Integer.valueOf(groups)));
        }
        return GygResponse.error(code,failure.message(),extras);
    }
    private static String value(Failure failure,String field) {
        return failure.issues().stream().filter(i -> field.equals(i.field())).map(Issue::message).findFirst().orElse(null);
    }
}
