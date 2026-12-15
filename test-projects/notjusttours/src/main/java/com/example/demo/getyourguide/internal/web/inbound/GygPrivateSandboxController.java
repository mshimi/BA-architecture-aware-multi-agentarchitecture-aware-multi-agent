package com.example.demo.getyourguide.internal.web.inbound;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.getyourguide.internal.domain.reservation.*;
import com.example.demo.getyourguide.internal.domain.booking.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.queries.GygProductQueries;
import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.web.inbound.request.*;
import com.example.demo.getyourguide.internal.web.inbound.response.*;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.i18n.Translated;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.web.bind.annotation.*;

/** Real persisted admin products, explicitly isolated Sandbox route. Certification remains on its
 * existing route. There is no production fallback to simulated source facts or these offers. */
@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnExpression("'${app.getyourguide.test.base-path:}' != ''")
@RequestMapping("/gyg-sandbox/1")
public class GygPrivateSandboxController {
    private static final ChannelEnvironment ENV=ChannelEnvironment.SANDBOX;
    private final PrivateSandboxBookingHandler handler;private final GygReservationRepository reservations;
    private final GygProductQueries products;private final GygProperties properties;
    public GygPrivateSandboxController(PrivateSandboxBookingHandler handler,GygReservationRepository reservations,GygProductQueries products,GygProperties properties) {
        this.handler=handler;this.reservations=reservations;this.products=products;this.properties=properties;
    }
    private static SupplierProductId id(String value) { return new SupplierProductId(GygRequestParser.requireText(value,"productId")); }
    private static Departure departure(String text) {
        var d=GygRequestParser.parseDateTime(text,"dateTime");return new Departure(d.toLocalDate(),d.toLocalTime(),d.getOffset(),d.getOffset());
    }
    private static ParticipantConfiguration party(List<BookingItemData> items) {
        if(items==null||items.isEmpty()||items.size()>100) throw new IllegalArgumentException("bookingItems required");
        return new ParticipantConfiguration(items.stream().map(i->new ParticipantLine(TicketCategory.valueOf(i.getCategory()),i.getCount()==null?1:i.getCount(),i.getGroupSize())).toList());
    }
    private static String text(Translated<String> value) {return value==null?"":value.raw().entrySet().stream().sorted(Comparator.comparing(e->String.valueOf(e.getKey()).equals("ENGLISH")?"":String.valueOf(e.getKey()))).map(Map.Entry::getValue).findFirst().orElse("");}
    private GygResponse failure(Failure f,GygErrorCode missing) {
        var code=switch(f.kind()) {
            case NOT_FOUND -> missing;
            case INSUFFICIENT_CAPACITY,NOT_READY,UNSUPPORTED_DEPARTURE,CUTOFF_REACHED -> GygErrorCode.NO_AVAILABILITY;
            case RESERVATION_EXPIRED -> GygErrorCode.INVALID_RESERVATION;
            case INTERNAL_FAILURE,SOURCE_UNAVAILABLE -> GygErrorCode.INTERNAL_SYSTEM_FAILURE;
            default -> GygErrorCode.VALIDATION_FAILURE;
        };return GygResponse.error(code,f.message());
    }
    private GygResponse validateItems(String productId,List<BookingItemData> items) {
        if(items==null||items.isEmpty()) throw new IllegalArgumentException("bookingItems required");
        var option=handler.resolve(ENV,id(productId)).option();
        for(var item:items) if(item==null||!"GROUP".equals(item.getCategory())) return GygResponse.error(GygErrorCode.INVALID_TICKET_CATEGORY,"Only GROUP is sold",Map.of("ticketCategory",item==null?"":Objects.toString(item.getCategory(),"")));
        int max=option.mapping().privatePackage().maximumParticipants();
        if(items.size()!=1 || items.getFirst().getCount()!=null && items.getFirst().getCount()!=1 || items.getFirst().getGroupSize()==null || items.getFirst().getGroupSize()<1 || items.getFirst().getGroupSize()>max)
            return GygResponse.error(GygErrorCode.INVALID_PARTICIPANTS_CONFIGURATION,"One group of 1–"+max+" people is required",Map.of("participantsConfiguration",Map.of("min",1,"max",max),"groupConfiguration",Map.of("max",1)));
        return null;
    }
    @GetMapping({"/get-availabilities","/get-availabilities/"})
    public GygResponse availability(@RequestParam String productId,@RequestParam String fromDateTime,@RequestParam String toDateTime) {
        return handler.execute(new QueryAvailabilityUseCase.Query(ENV,id(productId),GygRequestParser.parseDateTime(fromDateTime,"fromDateTime"),GygRequestParser.parseDateTime(toDateTime,"toDateTime")))
            .fold(response->GygResponse.ok(new AvailabilitiesResponse(response.occurrences().stream().filter(o -> {
            if(!o.retailPrices().isEmpty())return true;
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Skipping GYG departure without prepared prices: {}",o.departure());return false;
        }).map(o->new AvailabilityLine(
                GygRequestParser.format(OffsetDateTime.of(o.departure().date(),o.departure().startTime(),o.departure().offset())),productId,o.vacancies().orElse(0),o.cutoff().orElse(Duration.ZERO).toSeconds(),
                o.retailPrices().getFirst().unitPrice().currency().name(),new PricesByCategory(o.retailPrices().stream().map(p->new RetailPriceLine(GygTicketCategory.GROUP,minor(p.unitPrice()))).toList()),List.of(),List.of())).toList())),
                f->GygResponse.error(f.kind()==FailureKind.NOT_FOUND?GygErrorCode.INVALID_PRODUCT:GygErrorCode.VALIDATION_FAILURE,f.message()));
    }
    private static long minor(Money m) {return m.amount().movePointRight(m.currency().fractionDigits()).longValueExact();}
    @PostMapping({"/reserve","/reserve/"})
    public GygResponse reserve(@RequestBody ReserveRequest request) {
        var d=GygRequestParser.requireData(request.getData());var invalid=validateItems(d.getProductId(),d.getBookingItems());if(invalid!=null)return invalid;
        return handler.execute(new ReserveDepartureUseCase.Command(ENV,id(d.getProductId()),departure(d.getDateTime()),party(d.getBookingItems()),new GygReferences(d.getGygBookingReference(),d.getGygActivityReference())))
            .fold(r->GygResponse.ok(new ReservedResponse(r.reference().value(),GygRequestParser.format(r.expiresAt().atOffset(ZoneOffset.UTC)))),f->failure(f,GygErrorCode.INVALID_PRODUCT));
    }
    @PostMapping({"/book","/book/"})
    public GygResponse book(@RequestBody BookRequest request) {
        var d=GygRequestParser.requireData(request.getData());
        // Party is checked against the frozen reservation in the use case, including after option edits.
        var currency=GygRequestParser.requireText(d.getCurrency(),"currency");
        var participants=party(d.getBookingItems());
        var lines=d.getBookingItems().stream().map(i->{
            if(i.getRetailPrice()==null||i.getRetailPrice()<0)throw new IllegalArgumentException("retailPrice in minor units is required");
            return new SuppliedRetailPrice.Line(TicketCategory.valueOf(i.getCategory()),i.getCount()==null?1:i.getCount(),i.getGroupSize(),i.getRetailPrice());
        }).toList();
        var travelers=d.getTravelers()==null?List.<Traveler>of():d.getTravelers().stream().map(t->new Traveler(t.getFirstName(),t.getLastName(),t.getEmail(),t.getPhoneNumber())).toList();
        return handler.execute(new ConfirmBookingUseCase.Command(ENV,new SupplierReservationReference(GygRequestParser.requireText(d.getReservationReference(),"reservationReference")),
            id(d.getProductId()),new GygReferences(d.getGygBookingReference(),d.getGygActivityReference()),departure(d.getDateTime()),participants,
            new SuppliedRetailPrice(currency,lines,SuppliedRetailPrice.total(lines),false),travelers,Optional.ofNullable(d.getTravelerHotel()).map(h->new PickupDetails(h,null,d.getComment()))))
            .fold(b->GygResponse.ok(new BookedResponse(b.tickets().stream().map(t->new TicketLine(GygTicketCategory.valueOf(t.category().name()),t.code(),GygTicketCodeType.valueOf(t.codeType().name()))).toList(),b.reference().value())),f->failure(f,GygErrorCode.INVALID_RESERVATION));
    }
    @PostMapping({"/cancel-reservation","/cancel-reservation/"})
    public GygResponse release(@RequestBody CancelReservationRequest request) {
        var d=GygRequestParser.requireData(request.getData());var ref=new SupplierReservationReference(GygRequestParser.requireText(d.getReservationReference(),"reservationReference"));
        var found=reservations.findByReference(ENV,ref);
        if(found.isEmpty())return GygResponse.ok(Map.of());
        return handler.execute(new ReleaseReservationUseCase.Command(ENV,ref,found.get().snapshot().option().supplierProductId(),new GygReferences(d.getGygBookingReference(),d.getGygActivityReference())))
            .fold(r->GygResponse.ok(Map.of()),f->failure(f,GygErrorCode.INVALID_RESERVATION));
    }
    @PostMapping({"/cancel-booking","/cancel-booking/"})
    public GygResponse cancel(@RequestBody CancelBookingRequest request) {
        var d=GygRequestParser.requireData(request.getData());
        return handler.execute(new CancelBookingUseCase.Command(ENV,new SupplierBookingReference(GygRequestParser.requireText(d.getBookingReference(),"bookingReference")),id(d.getProductId()),new GygReferences(d.getGygBookingReference(),null),Optional.empty()))
            .fold(b->b.previousState()==BookingState.CANCELLED?GygResponse.error(GygErrorCode.BOOKING_ALREADY_CANCELLED,"Booking already cancelled"):GygResponse.ok(Map.of()),f->failure(f,GygErrorCode.INVALID_BOOKING));
    }
    @GetMapping({"/suppliers/{supplierId}/products","/suppliers/{supplierId}/products/"})
    public GygResponse products(@PathVariable String supplierId) {
        if(!properties.supplierId().equals(supplierId))return GygResponse.error(GygErrorCode.INVALID_SUPPLIER,"Unknown supplier");
        var items=new ArrayList<SupplierProductLine>();
        for(int page=0;page<100;page++) {
            var found=products.list(new GygProductQueries.Query(ENV,page,100));
            for(var product:found.items()) products.find(ENV,product.id()).ifPresent(p->{for(var o:p.options())if(o.mapping().privatePackage()!=null)items.add(new SupplierProductLine(o.supplierProductId(),text(o.title())));});
            if((page+1)*100>=found.total())break;
        }return GygResponse.ok(new SupplierProductsResponse(properties.supplierId(),properties.supplierName(),items));
    }
    @GetMapping({"/products/{productId}/pricing-categories","/products/{productId}/pricing-categories/"})
    public GygResponse categories(@PathVariable String productId) {
        var option=handler.resolve(ENV,id(productId)).option();
        var price=handler.referencePrice(id(productId));
        return GygResponse.ok(new PricingCategoriesResponse(List.of(new PricingCategoryLine(GygTicketCategory.GROUP,1,1,1,option.mapping().privatePackage().maximumParticipants(),null,null,GygBookingCategory.STANDARD,List.of(new PriceLine(GygPriceType.RETAIL_PRICE,minor(price),price.currency().name()))))));
    }
    @GetMapping({"/products/{productId}","/products/{productId}/"})
    public GygResponse details(@PathVariable String productId) {
        var option=handler.resolve(ENV,id(productId)).option();
        return GygResponse.ok(new ProductDetailsResponse(properties.supplierId(),text(option.title()),text(option.description()),null,
            new ProductConfiguration(new ParticipantsConfigurationView(1,option.mapping().privatePackage().maximumParticipants()))));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    GygResponse invalid(IllegalArgumentException ex) {return GygResponse.error(GygErrorCode.VALIDATION_FAILURE,Objects.toString(ex.getMessage(),"Invalid request"));}
    @ExceptionHandler(PrivateSandboxBookingHandler.Rejected.class)
    GygResponse rejected(PrivateSandboxBookingHandler.Rejected ex) {return failure(new Failure(ex.kind,ex.getMessage(),List.of()),GygErrorCode.INVALID_PRODUCT);}
}
