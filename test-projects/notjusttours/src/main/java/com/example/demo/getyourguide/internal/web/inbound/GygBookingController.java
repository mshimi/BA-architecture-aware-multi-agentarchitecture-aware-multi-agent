package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.CancelBookingUseCase;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.web.inbound.request.*;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

/** Standard GYG cancellation of persisted shared/private bookings. */
@RestController
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
class GygBookingController {
    private final CancelBookingUseCase bookings;
    private final GygProperties properties;
    private final ChannelEnvironment environment;
    GygBookingController(CancelBookingUseCase bookings,GygProperties properties,
            @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment) {
        this.bookings=bookings;this.properties=properties;this.environment=environment;
    }
    @PostMapping({"/cancel-booking/", "/cancel-booking"})
    GygResponse cancelBooking(@RequestBody CancelBookingRequest request,HttpServletRequest http) {
        var data=GygRequestParser.requireData(request.getData());
        var reference=new SupplierBookingReference(GygRequestParser.requireText(data.getBookingReference(),"bookingReference"));
        var product=new SupplierProductId(GygRequestParser.requireText(data.getProductId(),"productId"));
        var refs=new GygReferences(GygRequestParser.requireText(data.getGygBookingReference(),"gygBookingReference"),null);
        boolean test=!properties.test().basePath().equals(properties.basePath())
                && http.getRequestURI().substring(http.getContextPath().length()).startsWith(properties.test().basePath()+"/1/");
        return bookings.execute(new CancelBookingUseCase.Command(test?ChannelEnvironment.SANDBOX:environment,reference,product,refs,Optional.empty()))
                .fold(result -> result.previousState()==BookingState.CANCELLED
                        ?GygResponse.error(GygErrorCode.BOOKING_ALREADY_CANCELLED,"Booking has already been cancelled")
                        :GygResponse.ok(Map.of()),failure -> GygResponse.error(switch(failure.kind()) {
                            case NOT_FOUND,REFERENCE_MISMATCH,INVALID_STATE -> GygErrorCode.INVALID_BOOKING;
                            case BOOKING_REDEEMED -> GygErrorCode.BOOKING_REDEEMED;
                            case BOOKING_IN_PAST -> GygErrorCode.BOOKING_IN_PAST;
                            case INVALID_INPUT -> GygErrorCode.VALIDATION_FAILURE;
                            default -> GygErrorCode.INTERNAL_SYSTEM_FAILURE;
                        },failure.message()));
    }
}
