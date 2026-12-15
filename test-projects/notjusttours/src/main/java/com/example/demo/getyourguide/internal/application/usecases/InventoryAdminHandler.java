package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Service
public class InventoryAdminHandler implements InventoryAdminUseCase, ApplySourceSeatSnapshotUseCase {
    private final GygInventoryPoolRepository pools;
    private final GygInventoryDayRepository days;
    private final GygProductRepository products;
    private final SourceSeatAvailabilityGateway source;
    private final InventoryCommandJournal commands;
    private final InventoryChanges changes;
    private final Clock clock;
    private final TransactionTemplate tx;
    public InventoryAdminHandler(GygInventoryPoolRepository pools,GygInventoryDayRepository days,GygProductRepository products,
            SourceSeatAvailabilityGateway source,InventoryCommandJournal commands,InventoryChanges changes,Clock clock,PlatformTransactionManager manager) {
        this.pools=pools; this.days=days; this.products=products; this.source=source; this.commands=commands; this.changes=changes; this.clock=clock;
        tx=new TransactionTemplate(manager);
    }
    private <T> T command(UseCaseContract.AdminContext context,Object payload,Class<T> type,java.util.function.Supplier<T> work) {
        Objects.requireNonNull(context.actorId());
        return tx.execute(status->commands.execute(context.environment(),context.commandKey().orElseThrow(),payload,type,work));
    }
    public PoolView prepare(Prepare c) {
        return command(c.context(),c,PoolView.class,()->{
            UUID id=GygInventoryPool.canonicalId(c.context().environment(),Objects.requireNonNull(c.excursionId()));
            pools.lock(c.context().environment(),id);
            var product=products.findByIdForUpdate(c.context().environment(),c.productId()).orElseThrow();
            if(product.version()!=c.productVersion()) throw new GygRepositoryConflictException("Product changed; reload before binding inventory");
            if(c.optionIds()==null || c.optionIds().isEmpty() || c.optionIds().size()>100 || new HashSet<>(c.optionIds()).size()!=c.optionIds().size())
                throw new IllegalArgumentException("Select distinct options from this excursion");
            for(UUID optionId:c.optionIds()) {
                var option=product.snapshot().options().stream().filter(o->o.id().equals(optionId)).findFirst().orElseThrow();
                if(option.mapping()!=null && option.mapping().privatePackage()!=null) throw new IllegalArgumentException("Private package resources are configured in Private packages");
                if(option.mapping()==null || !option.mapping().excursionId().equals(c.excursionId())) throw new IllegalArgumentException("All selected options must use the same source excursion");
            }
            var pool=pools.find(c.context().environment(),id).orElseGet(()->pools.save(GygInventoryPool.create(c.context().environment(),c.excursionId(),c.label(),c.context().actorId(),clock.instant())));
            boolean changed=false;
            for(UUID optionId:c.optionIds()) changed|=product.bindOptionInventory(optionId,new InventoryBinding(id,CapacityUnit.PERSON,CapacityConsumption.PER_PARTICIPANT),c.context().actorId(),clock.instant());
            if(changed) { products.save(product); changes.record(c.context().environment(),id,null); }
            return view(pool,c.date());
        });
    }
    public PoolView configure(Configure c) {
        return command(c.context(),c,PoolView.class,()->{
            var pool=locked(c.context().environment(),c.poolId());
            if(pool.version()!=c.expectedVersion()) throw new GygRepositoryConflictException("Pool changed; reload before saving");
            Objects.requireNonNull(c.limit(),"Choose a sales limit");
            var stored=days.findByPool(c.context().environment(),c.poolId(),LocalDate.of(1900,1,1),LocalDate.of(9999,12,31),1000);
            if(stored.size()==1000) throw new IllegalStateException("Too many stored days for a default change; configure individual days");
            if(!Objects.equals(pool.snapshot().limit(),c.limit())) {
                if(stored.stream().noneMatch(d->d.snapshot().source()!=null)) throw new IllegalStateException("Refresh source capacity before changing the limit");
                // Unverified dates remain closed; their absence must not prevent editing a verified default.
                for(var day:stored) if(day.snapshot().overrideLimit()==null && day.snapshot().source()!=null) day.validateLimit(c.limit(),clock.instant());
            }
            if(!c.paused()) {
                var day=days.findById(new InventoryDayId(c.context().environment(),c.poolId(),c.date())).orElseThrow(()->new IllegalStateException("Refresh the selected date before resuming"));
                String blocked=day.blockedReason(false,clock.instant());
                if(blocked!=null) throw new IllegalStateException(blocked);
            }
            pool.configure(c.label(),c.limit(),c.paused(),c.context().actorId(),clock.instant());
            pool=pools.save(pool); changes.record(c.context().environment(),c.poolId(),null);
            return view(pool,c.date());
        });
    }
    public PoolView override(Override c) {
        return command(c.context(),c,PoolView.class,()->{
            var pool=locked(c.context().environment(),c.poolId());
            var day=days.findByIdForUpdate(new InventoryDayId(c.context().environment(),c.poolId(),c.date())).orElseThrow();
            if(day.version()!=c.expectedVersion()) throw new GygRepositoryConflictException("Inventory day changed; reload before saving");
            day.configureLimit(c.limit(),pool.snapshot().limit(),clock.instant()); days.save(day);
            changes.record(c.context().environment(),c.poolId(),c.date()); return view(pool,c.date());
        });
    }
    public PoolView refresh(Refresh c) {
        var pool=pools.find(c.context().environment(),c.poolId()).orElseThrow();
        requireSharedPool(pool);
        var outcome=source.fetch(new SourceSeatAvailabilityGateway.Query(c.context().environment(),pool.snapshot().excursionId(),c.date()));
        return command(c.context(),c,PoolView.class,()->{
            var current=locked(c.context().environment(),c.poolId());
            requireSharedPool(current);
            var id=new InventoryDayId(c.context().environment(),c.poolId(),c.date());
            var day=days.findByIdForUpdate(id).orElseGet(()->GygInventoryDay.create(id));
            if(outcome.snapshot()==null) day.sourceUnavailable(outcome.unavailableReason());
            else day.apply(outcome.snapshot(),current.snapshot().excursionId());
            days.save(day); changes.record(c.context().environment(),c.poolId(),c.date()); return view(current,c.date());
        });
    }
    public void apply(SourceSeatSnapshot snapshot) {
        tx.executeWithoutResult(status->{
            UUID poolId=GygInventoryPool.canonicalId(snapshot.environment(),snapshot.excursionId());
            var pool=locked(snapshot.environment(),poolId);
            requireSharedPool(pool);
            var id=new InventoryDayId(snapshot.environment(),poolId,snapshot.date());
            var day=days.findByIdForUpdate(id).orElseGet(()->GygInventoryDay.create(id));
            if(day.apply(snapshot,pool.snapshot().excursionId())) { days.save(day); changes.record(snapshot.environment(),poolId,snapshot.date()); }
        });
    }
    public List<PoolView> inspect(ChannelEnvironment environment,UUID productId,LocalDate date) {
        var product=products.findById(environment,productId).orElseThrow();
        return product.snapshot().options().stream().filter(o->o.configuration()!=null && o.configuration().inventory()!=null)
            .map(o->o.configuration().inventory().poolId()).distinct()
            .map(id->pools.find(environment,id).orElseThrow()).map(p->view(p,date)).toList();
    }
    private GygInventoryPool locked(ChannelEnvironment env,UUID id) { pools.lock(env,id); return pools.find(env,id).orElseThrow(); }
    private void requireSharedPool(GygInventoryPool pool) {
        var s=pool.snapshot();
        var owners=products.findByExcursionId(s.environment(),s.excursionId(),1000);
        if(owners.size()==1000 || owners.stream().flatMap(p->p.snapshot().options().stream()).anyMatch(o->
                o.mapping().privatePackage()!=null && o.configuration()!=null && o.configuration().inventory()!=null
                && o.configuration().inventory().poolId().equals(s.id())))
            throw new IllegalArgumentException("Manage private capacity in Private resources; passenger-seat refresh is not supported");
    }
    private PoolView view(GygInventoryPool pool,LocalDate date) {
        Objects.requireNonNull(date); var s=pool.snapshot();
        var day=days.findById(new InventoryDayId(s.environment(),s.id(),date)).orElse(null);
        var facts=day==null ? null : day.snapshot().source();
        var owners=products.findByExcursionId(s.environment(),s.excursionId(),1000);
        if(owners.size()==1000) throw new IllegalStateException("Too many linked products for this inventory view");
        var options=owners.stream().flatMap(p->p.snapshot().options().stream().filter(o->o.configuration()!=null && o.configuration().inventory()!=null && o.configuration().inventory().poolId().equals(s.id()))
            .map(o->new LinkedOption(p.snapshot().id(),o.id(),o.title(),o.supplierProductId().value()))).toList();
        var buckets=new ArrayList<BucketView>();
        if(facts!=null) facts.buckets().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry->{
            String key=entry.getKey(); var seats=entry.getValue();
            int used=day.committed(key,clock.instant());
            buckets.add(new BucketView(key,seats.capacity(),seats.otherChannelCommitted(),day.held(key,clock.instant()),day.booked(key),
                day.effectivePolicy(s.limit()).effective(seats.capacity()),day.available(key,s.limit(),s.paused(),clock.instant()),
                (int)Math.min(Integer.MAX_VALUE,Math.max(0,(long)used+seats.otherChannelCommitted()-seats.capacity()))));
        });
        return new PoolView(s.id(),pool.version(),s.excursionId(),s.label(),s.limit(),s.paused(),date,day==null?null:day.version(),
            day==null?null:day.snapshot().overrideLimit(),facts==null?null:facts.scope().name(),facts==null?null:facts.unit().name(),facts==null?null:facts.origin().name(),
            facts==null?null:facts.observedAt(),facts==null?null:facts.validUntil(),
            day==null?"Source seat information has not been loaded":day.blockedReason(s.paused(),clock.instant()),buckets,options);
    }
}
