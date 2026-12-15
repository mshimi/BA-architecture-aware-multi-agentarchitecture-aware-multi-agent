package com.example.demo.getyourguide.internal.web.admin;
import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}/options/{optionId}/rules")
public class GygOptionRulesAdminController {
    private final ConfigureOptionAttendanceUseCase attendance;private final ConfigureOptionTicketingUseCase ticketing;private final ConfigureOptionBookingTermsUseCase terms;
    private final GygProductRepository products;private final OptionPricingSourceGateway sources;private final ProductSourceGateway productSources;
    public GygOptionRulesAdminController(ConfigureOptionAttendanceUseCase attendance,ConfigureOptionTicketingUseCase ticketing,ConfigureOptionBookingTermsUseCase terms,GygProductRepository products,OptionPricingSourceGateway sources,ProductSourceGateway productSources) {
        this.attendance=attendance;this.ticketing=ticketing;this.terms=terms;this.products=products;this.sources=sources;this.productSources=productSources;
    }
    @GetMapping
    public ResponseEntity<?> inspect(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,JwtAuthenticationToken auth) {
        GygDraftEditAdminController.context(environment,"read",auth);
        var p=products.findById(environment,productId).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Product not found"));
        var o=p.snapshot().options().stream().filter(x->x.id().equals(optionId)).findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Option not found"));
        var c=o.configuration();var a=c==null?null:c.attendance();var t=c==null?null:c.ticketing();
        var source=productSources.find(o.mapping().excursionId()).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Source not found"));
        var pricingSource=sources.find(o.mapping().excursionId()).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"Source costing not found"));
        return ResponseEntity.ok().header("Cache-Control","no-store").body(new Details(p.version(),a!=null,
            a instanceof Attendance.MeetingPoint point?point.address():source.meetingPointAddress(),
            t instanceof TicketingPolicy.Individual i?new Tickets("INDIVIDUAL",i.categories(),i.participantsPerBooking()):t instanceof TicketingPolicy.Group g?new Tickets("GROUP",List.of(),g.participantsPerGroup()):null,
            c==null?null:c.bookingTerms(),pricingSource,CatalogTicketingMapper.derive(pricingSource,o.mapping().attendance().kind()!=DraftAttendance.Kind.MEETING_POINT),t!=null && t.fromCatalog()));
    }
    @PostMapping("/attendance")
    public ResponseEntity<?> attendance(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,@RequestHeader("Idempotency-Key") String key,@RequestBody Version request,JwtAuthenticationToken auth) {
        return GygDraftEditAdminController.response(attendance.execute(new ConfigureOptionAttendanceUseCase.Command(GygDraftEditAdminController.context(environment,key,auth),productId,optionId,request.expectedVersion())));
    }
    @PostMapping("/ticketing")
    public ResponseEntity<?> ticketing(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,@RequestHeader("Idempotency-Key") String key,@RequestBody TicketRequest request,JwtAuthenticationToken auth) {
        TicketingPolicy policy=switch(request.tickets().mode()) {case "INDIVIDUAL"->new TicketingPolicy.Individual(request.tickets().categories(),request.tickets().participants(),request.fromCatalog());case "GROUP"->new TicketingPolicy.Group(request.tickets().participants(),new QuantityRange(1,1),request.fromCatalog());default->throw new IllegalArgumentException("Choose individual or group ticketing");};
        return GygDraftEditAdminController.response(ticketing.execute(new ConfigureOptionTicketingUseCase.Command(GygDraftEditAdminController.context(environment,key,auth),productId,optionId,request.expectedVersion(),policy,request.catalogFingerprint())));
    }
    @PostMapping("/booking-terms")
    public ResponseEntity<?> terms(@PathVariable ChannelEnvironment environment,@PathVariable UUID productId,@PathVariable UUID optionId,@RequestHeader("Idempotency-Key") String key,@RequestBody TermsRequest request,JwtAuthenticationToken auth) {
        return GygDraftEditAdminController.response(terms.execute(new ConfigureOptionBookingTermsUseCase.Command(GygDraftEditAdminController.context(environment,key,auth),productId,optionId,request.expectedVersion(),request.terms())));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException ex) {return ResponseEntity.unprocessableContent().body(Map.of("message",ex.getMessage()));}
    public record Details(long productVersion,boolean attendanceConfigured,String meetingPointAddress,Tickets tickets,ChannelBookingTerms bookingTerms,OptionPricingSourceGateway.Source source,CatalogTicketingMapper.Proposal catalogTickets,boolean ticketsFromCatalog) {}
    public record Tickets(String mode,List<CategoryDefinition> categories,QuantityRange participants) {
        public Tickets {if(mode==null || categories==null || participants==null)throw new IllegalArgumentException("Ticket mode, categories and participant limits are required");categories=List.copyOf(categories);}
    }
    public record Version(Long expectedVersion) {public Version {if(expectedVersion==null || expectedVersion<0)throw new IllegalArgumentException("Product version is required");}}
    public record TicketRequest(Long expectedVersion,Tickets tickets,Boolean fromCatalog,String catalogFingerprint) {public TicketRequest {fromCatalog=Boolean.TRUE.equals(fromCatalog);if(expectedVersion==null || expectedVersion<0 || tickets==null)throw new IllegalArgumentException("Product version and tickets are required");}}
    public record TermsRequest(Long expectedVersion,ChannelBookingTerms terms) {public TermsRequest {if(expectedVersion==null || expectedVersion<0 || terms==null)throw new IllegalArgumentException("Product version and booking terms are required");}}
}
