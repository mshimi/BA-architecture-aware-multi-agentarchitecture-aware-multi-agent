package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.OptionNetQuoteGateway;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.PreviewPriceCalculation;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.*;
import com.example.demo.shared.domain.Result;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PreviewOptionPriceHandler implements PreviewOptionPriceUseCase {
    private final PrivatePackagePricing privatePrices;
    private final GygProductRepository products;private final OptionNetQuoteGateway source;private final Clock clock;
    private final com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository configuration;
    public PreviewOptionPriceHandler(GygProductRepository products,OptionNetQuoteGateway source,Clock clock,com.example.demo.getyourguide.internal.domain.configuration.GygConfigurationRepository configuration,PrivatePackagePricing privatePrices){this.privatePrices=privatePrices;this.configuration=configuration;this.products=products;this.source=source;this.clock=clock;}
    @Transactional(readOnly=true)
    public Result<Response,Failure> execute(Query q) {
        if(q==null || q.context()==null || q.context().actorId()==null || q.context().environment()==null)
            return failure(FailureKind.FORBIDDEN,"Administrator context is required");
        if(q.productId()==null || q.optionId()==null || q.expectedVersion()<0 || q.date()==null || q.time()==null || q.time().getSecond()!=0 || q.time().getNano()!=0)
            return failure(FailureKind.INVALID_INPUT,"Choose a product version, date and starting time in hours and minutes");
        if(q.adults()<0 || q.adults()>100 || q.childAges()==null || q.childAges().size()>100 || q.childAges().stream().anyMatch(age->age==null || age<0 || age>17)
                || q.adults()+q.childAges().size()<1 || q.adults()+q.childAges().size()>100)
            return failure(FailureKind.INVALID_INPUT,"Sample party must contain 1–100 people; child ages must be 0–17");
        var found=products.findById(q.context().environment(),q.productId());
        if(found.isEmpty())return failure(FailureKind.NOT_FOUND,"Product not found");
        var product=found.get();
        if(product.version()!=q.expectedVersion())return failure(FailureKind.VERSION_CONFLICT,"Product changed. Reopen the preview to use its current pricing");
        var option=product.snapshot().options().stream().filter(o->o.id().equals(q.optionId())).findFirst();
        if(option.isEmpty())return failure(FailureKind.NOT_FOUND,"Option not found");
        var o=option.get();var config=o.configuration();
        if(o.mapping()==null || config==null || config.schedule()==null || config.pricing()==null)
            return failure(FailureKind.NOT_READY,"Configure the option schedule and pricing before previewing a dated price");
        if(config.schedule() instanceof RestrictSourceDepartures restricted && (!restricted.startTimes().contains(q.time())
                || !restricted.dateRanges().isEmpty() && restricted.dateRanges().stream().noneMatch(r->(r.from()==null || !q.date().isBefore(r.from())) && (r.until()==null || !q.date().isAfter(r.until())))))
            return failure(FailureKind.UNSUPPORTED_DEPARTURE,"This departure is outside the option's selected starting times or date windows");
        var settings=configuration.find(q.context().environment());
        if(config.pricing() instanceof com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.FromSource && settings.isEmpty())
            return failure(FailureKind.NOT_READY,"Save the GYG commission in GYG settings before calculating source prices");
        try {
            return source.quote(o.mapping(),q.date(),q.time(),q.adults(),q.childAges()).fold(net->{
                var zone=ZoneId.of(net.zoneId());var local=q.date().atTime(q.time());var offsets=zone.getRules().getValidOffsets(local);
                if(offsets.size()!=1)return failure(FailureKind.UNSUPPORTED_DEPARTURE,"This local time is ambiguous or absent during a clock change; choose another departure");
                var departure=OffsetDateTime.of(local,offsets.getFirst());
                if(!departure.toInstant().isAfter(clock.instant()))return failure(FailureKind.UNSUPPORTED_DEPARTURE,"Choose a future departure");
                if(o.mapping().privatePackage()!=null && q.adults()+q.childAges().size()>o.mapping().privatePackage().maximumParticipants())
                    throw new IllegalArgumentException("Party exceeds this private package maximum");
                var quote=PreviewPriceCalculation.calculate(config.pricing(),net.lines(),q.quantities(),q.adults()+q.childAges().size(),settings.map(s->s.commissionPercentage()).orElse(null));
                var notices=new ArrayList<String>();
                if(o.mapping().privatePackage()!=null) {
                    var fixed=privatePrices.calculate(o,q.date(),q.time(),settings.orElseThrow(()->new IllegalArgumentException("Save GYG settings first")).commissionPercentage());
                    quote=new PreviewPriceCalculation.Quote(List.of(new PreviewPriceCalculation.Line("Private group up to "+o.mapping().privatePackage().maximumParticipants(),1,fixed.selling(),fixed.selling())),fixed.selling());
                    notices.add("Fixed group price covers every permitted party size. Highest complete package cost: "+fixed.highestCost()+". Sample source cost above is for the actual party.");
                } else if(config.ticketing() instanceof com.example.demo.getyourguide.internal.domain.product.ticketing.TicketingPolicy.Group)
                    throw new IllegalArgumentException("Configure a private package before quoting GYG group prices");
                settings.ifPresent(s->{
                    notices.add("GYG configuration version "+s.version()+": commission "+s.commissionPercentage()+"%; booking closes "+s.minimumLeadHours()+" hours before departure ("+s.bookingDeadline(departure)+").");
                    if(!s.acceptsNewBooking(departure,clock.instant())) notices.add("Minimum booking lead time has been reached for this departure. This is a price preview only.");
                });
                if(settings.isEmpty()) notices.add("GYG minimum booking lead time has not been configured.");
                notices.add("Sample price only. No reservation, GYG capacity promise, ticket-age eligibility or sales-readiness assessment.");
                notices.add("Source NET is before catalog offers and storefront markup. Managed amounts already include pickup.");
                if(o.mapping().attendance()!=null && o.mapping().attendance().pickupGroup()!=null)notices.add("Uses the saved grouped pickup unit for every member area, with current source child transfer discounts.");
                if(net.onRequest())notices.add("Source excursion requires supplier confirmation; this price does not establish instant-booking eligibility.");
                return Result.success(new Response(product.version(),o.configurationRevision(),departure,net.zoneId(),clock.instant(),
                        net.excursionNet().currency().name(),net.excursionNet().amount().toPlainString(),net.transferNet().amount().toPlainString(),
                        net.excursionNet().add(net.transferNet()).amount().toPlainString(),quote.total().currency().name(),
                        quote.lines().stream().map(l->new Line(l.label(),l.quantity(),l.unitPrice().amount().toPlainString(),l.total().amount().toPlainString())).toList(),
                        quote.total().amount().toPlainString(),net.scheduleId(),net.priceRuleId(),notices));
            },f->Result.failure(new Failure(FailureKind.PRICE_UNAVAILABLE,f.message(),List.of(new Issue(f.code(),"departure",f.message())))));
        } catch(IllegalArgumentException invalid) { return failure(FailureKind.INVALID_INPUT,invalid.getMessage()); }
    }
    private static <T> Result<T,Failure> failure(FailureKind kind,String message){return Result.failure(new Failure(kind,message,List.of()));}
}
