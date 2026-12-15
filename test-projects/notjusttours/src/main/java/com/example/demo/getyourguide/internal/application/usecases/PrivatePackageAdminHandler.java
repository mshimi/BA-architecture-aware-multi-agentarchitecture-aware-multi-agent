package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.*;
import com.example.demo.getyourguide.internal.domain.product.schedule.OptionSchedulePolicy.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.configuration.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class PrivatePackageAdminHandler implements PrivatePackageAdminUseCase {
    private final GygProductRepository products;private final GygInventoryPoolRepository pools;private final GygInventoryDayRepository days;
    private final OptionPricingSourceGateway source;private final InventoryCommandJournal journal;private final InventoryChanges changes;
    private final PrivatePackagePricing pricing;private final PreparedPrivateDepartureRepository offers;
    private final GygConfigurationRepository settings;private final PrivateResourceAvailabilityGateway resources;private final Clock clock;
    public PrivatePackageAdminHandler(GygProductRepository products,GygInventoryPoolRepository pools,GygInventoryDayRepository days,
        OptionPricingSourceGateway source,InventoryCommandJournal journal,InventoryChanges changes,PrivatePackagePricing pricing,
        PreparedPrivateDepartureRepository offers,GygConfigurationRepository settings,PrivateResourceAvailabilityGateway resources,Clock clock) {
        this.products=products;this.pools=pools;this.days=days;this.source=source;this.journal=journal;this.changes=changes;
        this.pricing=pricing;this.offers=offers;this.settings=settings;this.resources=resources;this.clock=clock;
    }
    private static GygOption.State option(GygProduct product,UUID id) { return product.snapshot().options().stream().filter(o->o.id().equals(id)).findFirst().orElseThrow(); }
    private void admin(UseCaseContract.AdminContext context) { if(context==null || context.actorId()==null || context.environment()==null) throw new IllegalArgumentException("Admin context required"); }
    @Transactional
    public UseCaseContract.ProductView configure(Configure c) {
        admin(c.context());
        return journal.execute(c.context().environment(),c.context().commandKey().orElseThrow(),c,UseCaseContract.ProductView.class,()->{
            var original=products.findById(c.context().environment(),c.productId()).orElseThrow();var selected=option(original,c.optionId());
            UUID sourceId=selected.mapping().excursionId(),poolId=GygInventoryPool.canonicalId(c.context().environment(),sourceId);
            pools.lock(c.context().environment(),poolId);
            var product=products.findByIdForUpdate(c.context().environment(),c.productId()).orElseThrow();
            if(product.version()!=c.expectedVersion()) throw new GygRepositoryConflictException("Product changed; reload before editing");
            var profile=source.find(sourceId).orElseThrow();
            if(!profile.groupCosting() || profile.minimumParticipants()==null || profile.minimumParticipants()!=1 || profile.maximumParticipants()==null || c.maximumParticipants()>profile.maximumParticipants())
                throw new IllegalArgumentException("Fixed GROUP packages require a private source admitting one person and a finite maximum");
            var history=days.findByPool(c.context().environment(),poolId,LocalDate.of(1900,1,1),LocalDate.of(9999,12,31),1000);
            boolean hasHistory=history.stream().anyMatch(d->!d.snapshot().claims().isEmpty());
            boolean changesBookedPackage=!c.copy() && (selected.mapping().privatePackage()==null || selected.mapping().privatePackage().maximumParticipants()!=c.maximumParticipants());
            boolean hasPassengerHistory=history.stream().anyMatch(d->!d.snapshot().claims().isEmpty() && (d.snapshot().source()==null || d.snapshot().source().unit()!=CapacityUnit.GROUP));
            if(history.size()==1000 || hasPassengerHistory || hasHistory&&changesBookedPackage)
                throw new IllegalStateException("Resource history prevents changing this package maximum or converting passenger inventory. For existing private resources, add another package instead");
            var pool=pools.find(c.context().environment(),poolId).orElseGet(()->pools.save(GygInventoryPool.create(c.context().environment(),sourceId,"Private services",c.context().actorId(),clock.instant())));
            if(history.stream().anyMatch(d->d.snapshot().source()!=null&&d.snapshot().source().unit()!=CapacityUnit.GROUP)
                && (pool.snapshot().limit().mode()==GygSeatLimit.Mode.CAPPED || history.stream().anyMatch(d->d.snapshot().overrideLimit()!=null&&d.snapshot().overrideLimit().mode()==GygSeatLimit.Mode.CAPPED)))
                throw new IllegalArgumentException("Remove existing passenger-seat limits before configuring private resources; a seat limit cannot be reused as a number of private services");
            if(!pool.snapshot().paused()) { pool.configure(pool.snapshot().label(),pool.snapshot().limit(),true,c.context().actorId(),clock.instant());pools.save(pool); }
            product.configurePrivatePackage(c.optionId(),new PrivatePackage(c.maximumParticipants()),c.copy(),c.title(),poolId,c.context().actorId(),clock.instant());
            changes.record(c.context().environment(),poolId,null);
            return CreateProductHandler.view(products.save(product));
        });
    }
    public record SavedOffers(List<PreparedPrivateDeparture> offers) {}
    @Transactional
    public List<PreparedPrivateDeparture> prepare(Prepare c) {
        admin(c.context());
        if(c.context().environment()!=ChannelEnvironment.SANDBOX) throw new IllegalArgumentException("Departure simulation is Sandbox-only");
        return prepare(c, c, null, null);
    }
    @Transactional
    public List<PreparedPrivateDeparture> prepareManaged(PrepareManaged c) {
        admin(c.context());
        Objects.requireNonNull(c.capacity(), "Private resource capacity is required");
        if(c.expectedInventoryVersion() < -1) throw new IllegalArgumentException("Invalid inventory version");
        return prepare(new Prepare(c.context(),c.productId(),c.optionId(),c.expectedVersion(),c.date(),c.startTimes(),c.capacity().resources()),
                c,c.capacity(),c.expectedInventoryVersion());
    }
    private List<PreparedPrivateDeparture> prepare(Prepare c,Object command,PrivateResourceCapacity capacity,Long expectedInventoryVersion) {
        return journal.execute(c.context().environment(),c.context().commandKey().orElseThrow(),command,SavedOffers.class,()->{
            var original=products.findById(c.context().environment(),c.productId()).orElseThrow();var selected=option(original,c.optionId());
            UUID sourceId=selected.mapping().excursionId(),poolId=GygInventoryPool.canonicalId(c.context().environment(),sourceId);
            pools.lock(c.context().environment(),poolId);
            var product=products.findByIdForUpdate(c.context().environment(),c.productId()).orElseThrow();
            if(product.version()!=c.expectedVersion()) throw new GygRepositoryConflictException("Product changed; reload before preparing");
            if(product.snapshot().state()==ProductState.ARCHIVED) throw new IllegalArgumentException("Archived products cannot be prepared");
            if(c.date()==null || c.startTimes()==null || c.startTimes().isEmpty() || c.startTimes().size()>8 || c.startTimes().stream().anyMatch(t->t==null||t.getSecond()!=0||t.getNano()!=0) || new HashSet<>(c.startTimes()).size()!=c.startTimes().size())
                throw new IllegalArgumentException("Choose a date and 1–8 distinct starting times");
            var config=settings.find(c.context().environment()).orElseThrow(()->new IllegalArgumentException("Save GYG settings first"));
            var profile=source.find(sourceId).orElseThrow();
            var groupOptions=product.snapshot().options().stream().filter(o->o.mapping().excursionId().equals(sourceId)&&o.mapping().privatePackage()!=null).toList();
            if(groupOptions.isEmpty()) throw new IllegalArgumentException("Configure private packages first");
            var id=new InventoryDayId(c.context().environment(),poolId,c.date());
            var day=days.findByIdForUpdate(id).orElseGet(()->GygInventoryDay.create(id));
            if(expectedInventoryVersion!=null && day.version()!=expectedInventoryVersion)
                throw new GygRepositoryConflictException("Private inventory changed; reload before preparing");
            if(capacity!=null) {
                var owners=products.findByExcursionId(c.context().environment(),sourceId,1000);
                if(owners.size()==1000) throw new IllegalStateException("Too many products share this private resource");
                if(owners.stream().flatMap(p->p.snapshot().options().stream()).anyMatch(o->o.mapping().privatePackage()!=null
                        && o.mapping().excursionId().equals(sourceId) && o.mapping().privatePackage().maximumParticipants()>capacity.participantsPerResource()))
                    throw new IllegalArgumentException("Each resource must accommodate every package sharing this excursion");
                for(var time:c.startTimes()) if(day.committed(time.toString(),clock.instant())>capacity.resources())
                    throw new IllegalArgumentException("Private capacity cannot be lower than active holds and bookings");
            }
            List<PreparedPrivateDeparture> result=new ArrayList<>();ZoneId zone=null;
            for(var o:groupOptions) for(var time:c.startTimes()) {
                var configuration=o.configuration();
                if(configuration==null || configuration.attendance()==null || configuration.schedule()==null || configuration.pricing()==null)
                    throw new IllegalArgumentException("Save attendance, schedule and prices on every package before preparation");
                if(configuration.schedule() instanceof RestrictSourceDepartures restricted && (!restricted.startTimes().contains(time) || !restricted.dateRanges().isEmpty()&&restricted.dateRanges().stream().noneMatch(d->(d.from()==null||!c.date().isBefore(d.from()))&&(d.until()==null||!c.date().isAfter(d.until())))))
                    throw new IllegalArgumentException("Starting time is outside a package schedule");
                var price=pricing.calculate(o,c.date(),time,config.commissionPercentage());zone=ZoneId.of(price.source().zoneId());
                var offsets=zone.getRules().getValidOffsets(c.date().atTime(time));
                if(offsets.size()!=1) throw new IllegalArgumentException("Ambiguous departure time");
                var start=OffsetDateTime.of(c.date(),time,offsets.getFirst());
                if(!config.acceptsNewBooking(start,clock.instant())) throw new IllegalArgumentException("Departure is past its GYG cutoff");
                var offer=new PreparedPrivateDeparture(c.context().environment(),o.supplierProductId(),o.configurationRevision(),config.version(),
                    new Departure(c.date(),time,zone,offsets.getFirst()),price.highestCost(),price.selling(),clock.instant(),clock.instant().plus(Duration.ofHours(24)));
                offers.save(offer);result.add(offer);
            }
            long revision=day.snapshot().source()==null?0:day.snapshot().source().revision()+1;
            day.apply(capacity==null
                    ?resources.simulate(c.context().environment(),sourceId,c.date(),zone,c.startTimes(),c.simulatedResources(),profile.maximumParticipants(),revision,clock.instant())
                    :capacity.snapshot(c.context().environment(),sourceId,c.date(),zone,c.startTimes(),revision,clock.instant()),sourceId);
            if(day.blockedReason(false,clock.instant())!=null) throw new IllegalArgumentException(day.blockedReason(false,clock.instant()));
            var pool=pools.find(c.context().environment(),poolId).orElseThrow();
            day.validateLimit(day.effectivePolicy(pool.snapshot().limit()),clock.instant());days.save(day);
            pool.configure(pool.snapshot().label(),pool.snapshot().limit(),false,c.context().actorId(),clock.instant());pools.save(pool);
            changes.record(c.context().environment(),poolId,c.date());return new SavedOffers(List.copyOf(result));
        }).offers();
    }
}
