package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.domain.inventory.CapacityUnit;
import com.example.demo.getyourguide.internal.web.inbound.request.GygRequestParser;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import jakarta.servlet.http.HttpServletRequest;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

/** Existing supplier contract, backed by one saved GYG option. Test roots use Sandbox;
 * the primary root defaults to Production and can explicitly target Sandbox for local testing. */
@RestController
@RequestMapping({"${app.getyourguide.base-path:}/1", "${app.getyourguide.test.base-path:${app.getyourguide.base-path:}}/1"})
class GygAvailabilityController {
    private final QueryAvailabilityUseCase availability;private final GygProperties properties;private final ChannelEnvironment environment;
    GygAvailabilityController(QueryAvailabilityUseCase availability,GygProperties properties,
        @Value("${app.getyourguide.availability.environment:PRODUCTION}") ChannelEnvironment environment){
        this.availability=availability;this.properties=properties;this.environment=environment;
    }
    @GetMapping({"/get-availabilities/","/get-availabilities"})
    GygResponse availabilities(@RequestParam String productId,@RequestParam String fromDateTime,@RequestParam String toDateTime,HttpServletRequest request){
        boolean testing=!properties.test().basePath().equals(properties.basePath())&&request.getRequestURI().substring(request.getContextPath().length()).startsWith(properties.test().basePath()+"/1/");
        var query=new QueryAvailabilityUseCase.Query(testing?ChannelEnvironment.SANDBOX:environment,new SupplierProductId(GygRequestParser.requireText(productId,"productId")),
            GygRequestParser.parseDateTime(fromDateTime,"fromDateTime"),GygRequestParser.parseDateTime(toDateTime,"toDateTime"));
        return availability.execute(query).fold(response->GygResponse.ok(new AvailabilitiesResponse(response.occurrences().stream().filter(o -> {
            if(!o.retailPrices().isEmpty())return true;
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Skipping GYG departure without prepared prices: {}",o.departure());return false;
        }).map(o->{
            boolean byCategory=properties.availability().byCategory()&&o.capacityUnit().orElse(CapacityUnit.PERSON)!=CapacityUnit.GROUP;
            int vacancies=o.vacancies().orElse(0);
            return new AvailabilityLine(GygRequestParser.format(OffsetDateTime.of(o.departure().date(),o.departure().startTime(),o.departure().offset())),response.supplierProductId().value(),
                byCategory?null:vacancies,o.cutoff().orElse(Duration.ZERO).toSeconds(),o.retailPrices().getFirst().unitPrice().currency().name(),
                new PricesByCategory(o.retailPrices().stream().map(p->new RetailPriceLine(GygTicketCategory.valueOf(p.category().name()),p.unitPrice().amount().movePointRight(p.unitPrice().currency().fractionDigits()).longValueExact())).toList()),
                byCategory?o.retailPrices().stream().map(p->new VacancyByCategory(GygTicketCategory.valueOf(p.category().name()),vacancies)).toList():List.of(),List.of());
        }).toList())),failure->GygResponse.error(switch(failure.kind()){
            case NOT_FOUND->GygErrorCode.INVALID_PRODUCT;
            case INVALID_INPUT,UNSUPPORTED_DEPARTURE->GygErrorCode.VALIDATION_FAILURE;
            default->GygErrorCode.INTERNAL_SYSTEM_FAILURE;
        },failure.message()));
    }
}
