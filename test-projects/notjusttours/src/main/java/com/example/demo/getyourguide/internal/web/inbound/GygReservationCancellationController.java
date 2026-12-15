package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.reservation.SupplierReservationReference;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.web.inbound.request.*;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

/** Supplier cancel-reservation contract. No product ID is required; the saved hold identifies its pool. */
@RestController
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
public class GygReservationCancellationController {
    private final ReleaseReservationUseCase release;
    private final GygProperties properties;
    private final ChannelEnvironment environment;
    public GygReservationCancellationController(ReleaseReservationUseCase release,GygProperties properties,
            @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment) {
        this.release=release;this.properties=properties;this.environment=environment;
    }
    @PostMapping({"/cancel-reservation","/cancel-reservation/"})
    public GygResponse cancel(@RequestBody CancelReservationRequest request,HttpServletRequest http) {
        var data=GygRequestParser.requireData(request.getData());
        boolean test=!properties.test().basePath().equals(properties.basePath())
                && http.getRequestURI().substring(http.getContextPath().length()).startsWith(properties.test().basePath()+"/1/");
        var command=new ReleaseReservationUseCase.Command(test?ChannelEnvironment.SANDBOX:environment,
                new SupplierReservationReference(GygRequestParser.requireText(data.getReservationReference(),"reservationReference")),
                new GygReferences(GygRequestParser.requireText(data.getGygBookingReference(),"gygBookingReference"),data.getGygActivityReference()));
        return release.execute(command).fold(result -> GygResponse.ok(Map.of()),failure -> switch(failure.kind()) {
            // Preserve quiet cancellation for an absent/already-removed hold; never look across environments.
            case NOT_FOUND -> GygResponse.ok(Map.of());
            case INVALID_INPUT -> GygResponse.error(GygErrorCode.VALIDATION_FAILURE,failure.message());
            // A consumed hold or foreign references: the reservation is not in a state this call can release.
            case REFERENCE_MISMATCH,INVALID_STATE -> GygResponse.error(GygErrorCode.INVALID_RESERVATION,failure.message());
            default -> GygResponse.error(GygErrorCode.INTERNAL_SYSTEM_FAILURE,failure.message());
        });
    }
}
