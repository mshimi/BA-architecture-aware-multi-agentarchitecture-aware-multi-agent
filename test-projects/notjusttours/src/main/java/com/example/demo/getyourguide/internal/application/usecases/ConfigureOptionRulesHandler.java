package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.attendance.Attendance;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy;
import com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;
@Service
public class ConfigureOptionRulesHandler implements ConfigureOptionAttendanceUseCase,ConfigureOptionTicketingUseCase,ConfigureOptionBookingTermsUseCase {
    private final EditDraftProductHandler edits;private final ProductSourceGateway sources;private final OptionPricingSourceGateway pricing;private final GygConfigurationRepository settings;private final Clock clock;
    public ConfigureOptionRulesHandler(EditDraftProductHandler edits,ProductSourceGateway sources,OptionPricingSourceGateway pricing,GygConfigurationRepository settings,Clock clock) {
        this.edits=edits;this.sources=sources;this.pricing=pricing;this.settings=settings;this.clock=clock;
    }
    private GygOption.State option(GygProduct p,UUID id) { return p.snapshot().options().stream().filter(o->o.id().equals(id)).findFirst().orElseThrow(()->new NoSuchElementException("Option not found")); }
    public Result<UseCaseContract.ProductView,UseCaseContract.Failure> execute(ConfigureOptionAttendanceUseCase.Command c) {
        return edits.edit(c.context(),c.productId(),c.expectedVersion(),"CONFIGURE_ATTENDANCE",c.optionId(),p->{
            var o=option(p,c.optionId());var draft=o.mapping().attendance();
            var source=sources.find(o.mapping().excursionId()).orElseThrow(()->new IllegalArgumentException("Source excursion unavailable"));
            Attendance attendance;
            if(draft.kind()==DraftAttendance.Kind.MEETING_POINT) {
                if(source.pickupRequired() || source.meetingPointAddress()==null || source.meetingPointAddress().isBlank()) throw new IllegalArgumentException("The source does not offer this meeting point");
                attendance=new Attendance.MeetingPoint(source.meetingPointAddress());
            } else {
                var areas=draft.kind()==DraftAttendance.Kind.PICKUP_GROUP?draft.pickupGroup().areas().stream().map(a->new Attendance.PickupArea(a.areaId(),a.transferRuleId())).toList():List.of(new Attendance.PickupArea(draft.areaId(),draft.transferRuleId()));
                if(!source.pickupAvailable() || areas.stream().anyMatch(a->source.transfers().stream().noneMatch(t->t.areaId().equals(a.areaId()) && t.ruleId().equals(a.transferRuleId()))))
                    throw new IllegalArgumentException("One or more mapped pickup areas are no longer offered by the source");
                attendance=new Attendance.PickupZoneGroup("Mapped pickup areas",areas);
            }
            return p.configureOptionAttendance(c.optionId(),attendance,c.context().actorId(),clock.instant());
        });
    }
    public Result<UseCaseContract.ProductView,UseCaseContract.Failure> execute(ConfigureOptionTicketingUseCase.Command c) {
        return edits.edit(c.context(),c.productId(),c.expectedVersion(),"CONFIGURE_TICKETING",new PolicyPayload(c.optionId(),c.policy()),p->{
            var o=option(p,c.optionId());var source=pricing.find(o.mapping().excursionId()).orElseThrow(()->new IllegalArgumentException("Source ticket rules unavailable"));
            if(o.mapping().privatePackage()!=null) throw new IllegalArgumentException("Edit the private package to change its group limit; catalog categories cannot replace it");
            OptionRulesValidation.ticketing(c.policy(),o.configuration()==null?null:o.configuration().pricing());
            if(c.policy() instanceof TicketingPolicy.Individual individual) for(var category:individual.categories()) {
                if(category.ages().from()<(source.minimumAge()==null?0:source.minimumAge())) throw new IllegalArgumentException("Ticket ages must respect the source minimum age and child admission rules");
            }
            if(o.configuration()!=null && o.configuration().pricing() instanceof RetailPricingPolicy.FromSource && source.groupCosting()!=(c.policy() instanceof TicketingPolicy.Group))
                throw new IllegalArgumentException("Ticket unit must match source costing when prices come from source costs");
            CatalogTicketingMapper.validate(source,o.mapping().attendance().kind()!=DraftAttendance.Kind.MEETING_POINT,c.policy(),c.catalogFingerprint());
            return p.configureOptionTicketing(c.optionId(),c.policy(),c.context().actorId(),clock.instant());
        });
    }
    public Result<UseCaseContract.ProductView,UseCaseContract.Failure> execute(ConfigureOptionBookingTermsUseCase.Command c) {
        return edits.edit(c.context(),c.productId(),c.expectedVersion(),"CONFIGURE_BOOKING_TERMS",new PolicyPayload(c.optionId(),c.policy()),p->{
            return p.configureOptionBookingTerms(c.optionId(),c.policy(),c.context().actorId(),clock.instant());
        });
    }
    private record PolicyPayload(UUID optionId,Object policy) {}
}
