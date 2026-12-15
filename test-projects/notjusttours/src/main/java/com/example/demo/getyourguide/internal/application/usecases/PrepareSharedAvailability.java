package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.ticketing.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin preparation boundary. Supplier Basic credentials never impersonate an administrator.
 * A future source listener can populate these same GYG-owned price snapshots. */
@Service
public class PrepareSharedAvailability {
    private final GygProductRepository products;private final GygInventoryPoolRepository pools;private final GygInventoryDayRepository days;
    private final GygConfigurationRepository settings;private final OptionNetQuoteGateway quotes;private final OptionPricingSourceGateway profiles;
    private final PreparedOptionDepartureRepository prices;private final Clock clock;
    public PrepareSharedAvailability(GygProductRepository products,GygInventoryPoolRepository pools,GygInventoryDayRepository days,GygConfigurationRepository settings,
            OptionNetQuoteGateway quotes,OptionPricingSourceGateway profiles,PreparedOptionDepartureRepository prices,Clock clock){
        this.products=products;this.pools=pools;this.days=days;this.settings=settings;this.quotes=quotes;this.profiles=profiles;this.prices=prices;this.clock=clock;
    }
    @org.springframework.beans.factory.annotation.Value("${app.getyourguide.prepare.valid-for:P7D}")
    private Duration validFor=Duration.ofDays(7);
    private InventoryChanges changes;
    @org.springframework.beans.factory.annotation.Autowired
    public void setChanges(InventoryChanges changes){this.changes=changes;}
    /** A cache belongs to one range/job run, never to the singleton service or another administrator. */
    public static final class Run {
        final Map<UUID,OptionPricingSourceGateway.Source> profiles=new HashMap<>();
        final Map<QuoteKey,OptionNetQuoteGateway.Quote> quotes=new HashMap<>();
    }
    private record QuoteKey(ExcursionMapping mapping,LocalDate date,LocalTime time,int adults,List<Integer> ages){}
    @Transactional
    public int prepare(ChannelEnvironment env,UUID poolId,LocalDate date){return prepare(env,poolId,date,new Run());}
    @Transactional
    public int prepare(ChannelEnvironment env,UUID poolId,LocalDate date,Run run){
        if(validFor.compareTo(Duration.ofMinutes(20))<=0)throw new IllegalStateException("Prepared prices must remain valid beyond two preparation runs");
        int written=0;
        pools.lock(env,poolId);
        var pool=pools.find(env,poolId).orElseThrow();
        var day=days.findById(new InventoryDayId(env,poolId,date)).orElseThrow();var source=day.snapshot().source();
        if(source==null||source.unit()!=CapacityUnit.PERSON||day.blockedReason(false,clock.instant())!=null)return 0;
        var owners=products.findByExcursionId(env,pool.snapshot().excursionId(),1000);
        if(owners.size()==1000)throw new IllegalStateException("Too many products for preparation");
        var config=settings.find(env).orElseThrow(()->new IllegalArgumentException("Save GYG settings before refreshing selling availability"));
        for(var owner:owners)for(var option:owner.snapshot().options()){
            var c=option.configuration();
            if(c==null||c.inventory()==null||!c.inventory().poolId().equals(poolId)||c.attendance()==null||c.schedule()==null||c.pricing()==null
                    ||!(c.ticketing() instanceof TicketingPolicy.Individual tickets)||option.mapping().privatePackage()!=null)continue;
            if(!SalesReadiness.lifecycle(env,owner.snapshot().state(),option.state()))continue;
            var current=prices.find(env,option.supplierProductId(),date.atStartOfDay(source.zone()).toInstant(),date.plusDays(1).atStartOfDay(source.zone()).toInstant());
            var times=source.startTimes().stream().filter(time -> QueryOptionAvailability.allows(option,date,time)).toList();
            boolean fresh=times.stream().allMatch(time -> current.stream().anyMatch(p -> p.departure().startTime().equals(time)
                    && p.optionRevision()==option.configurationRevision() && p.configurationVersion()==config.version()
                    && Objects.equals(p.sourceRevision(),source.revision()) && p.validUntil().isAfter(clock.instant().plus(Duration.ofMinutes(20)))));
            if(fresh)continue;
            var profile=run.profiles.computeIfAbsent(option.mapping().excursionId(),id -> profiles.find(id).orElseThrow(()->new IllegalArgumentException("Source pricing unavailable")));
            if(profile.groupCosting())throw new IllegalArgumentException("Configure a private package for group source costing");
            for(var time:source.startTimes()){
                if(!QueryOptionAvailability.allows(option,date,time))continue;
                var offsets=source.zone().getRules().getValidOffsets(date.atTime(time));
                if(offsets.size()!=1)throw new IllegalArgumentException("Ambiguous source departure");
                var departure=new Departure(date,time,source.zone(),offsets.getFirst());
                if(!OffsetDateTime.of(date,time,offsets.getFirst()).toInstant().isAfter(clock.instant()))continue;
                List<CategoryRetailPrice> resolved=new ArrayList<>();
                for(var category:tickets.categories()){
                    Money cost=null;
                    // Inspect all ages in each mapped child band; a band may not hide different category prices.
                    var ages=category.sourceFare()==SourceFare.CHILD_BY_AGE?java.util.stream.IntStream.rangeClosed(category.ages().from(),category.ages().to()).boxed().toList():List.of(-1);
                    for(int age:ages){
                        int adults=Math.max(age<0?1:0,Objects.requireNonNull(profile.minimumParticipants())-(age<0?0:1));
                        var quoteKey=new QuoteKey(option.mapping(),date,time,adults,age<0?List.of():List.of(age));
                        var q=run.quotes.computeIfAbsent(quoteKey,key -> quotes.quote(key.mapping(),key.date(),key.time(),key.adults(),key.ages()).fold(x->x,f->{throw new IllegalArgumentException("Cannot prepare "+date+" "+time+": "+f.message());}));
                        if(q.onRequest()||!source.zone().getId().equals(q.zoneId()))throw new IllegalArgumentException("Source departure cannot be sold instantly in this timezone");
                        var line=age<0?q.lines().getFirst():q.lines().getLast();
                        var next=line.excursionNet().add(line.transferNet());
                        if(cost!=null&&!cost.equals(next))throw new IllegalArgumentException("Ticket category crosses different child costs; review its age mapping");
                        cost=next;
                    }
                    Money retail;
                    if(c.pricing() instanceof RetailPricingPolicy.FromSource derived)retail=derived.applyTo(cost,config.commissionPercentage());
                    else {
                        var managed=(RetailPricingPolicy.Managed)c.pricing();
                        var price=managed.prices().stream().filter(p->p.category()==category.category()).findFirst().orElseThrow(()->new IllegalArgumentException("Missing managed category price"));
                        if(price.participantTier()!=null)throw new IllegalArgumentException("Tiered selling prices are not supported by this availability adapter");
                        retail=price.unitPrice();
                        if(retail.currency()!=cost.currency()||retail.amount().multiply(java.math.BigDecimal.ONE.subtract(config.commissionPercentage().movePointLeft(2))).compareTo(cost.amount())<0)
                            throw new IllegalArgumentException("Managed category price does not cover source cost after commission");
                    }
                    resolved.add(new CategoryRetailPrice(category.category(),retail,null));
                }
                prices.save(new PreparedOptionDeparture(env,option.supplierProductId(),option.configurationRevision(),config.version(),departure,resolved,clock.instant(),clock.instant().plus(validFor),source.revision()));
                written++;
            }
        }
        if(written>0 && changes!=null)changes.record(env,poolId,date);
        return written;
    }
}
