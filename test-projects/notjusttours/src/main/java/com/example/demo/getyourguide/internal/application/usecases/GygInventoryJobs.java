package com.example.demo.getyourguide.internal.application.usecases;
import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.cron.CronJob;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Scheduler-driven source refresh and price preparation. Network reads happen outside pool locks. */
@Configuration
public class GygInventoryJobs {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(GygInventoryJobs.class);
    private final GygInventoryPoolRepository pools;private final GygProductRepository products;
    private final GygInventoryDayRepository days;private final SourceSeatAvailabilityGateway source;
    private final InventoryChanges changes;private final PrepareSharedAvailability preparation;
    private final Clock clock;private final TransactionTemplate tx;private final int horizon,maxDates;
    public GygInventoryJobs(GygInventoryPoolRepository pools,GygProductRepository products,GygInventoryDayRepository days,
            SourceSeatAvailabilityGateway source,InventoryChanges changes,PrepareSharedAvailability preparation,Clock clock,PlatformTransactionManager manager,
            @Value("${app.getyourguide.prepare.horizon-days:365}")int horizon,@Value("${app.getyourguide.prepare.max-dates-per-run:200}")int maxDates){
        if(horizon<1||horizon>730||maxDates<1||maxDates>1000)throw new IllegalArgumentException("Invalid preparation bounds");
        this.pools=pools;this.products=products;this.days=days;this.source=source;this.changes=changes;this.preparation=preparation;this.clock=clock;
        this.horizon=horizon;this.maxDates=maxDates;tx=new TransactionTemplate(manager);
    }
    @Bean CronJob gygRefreshSeatsJob(){return job("gyg-refresh-seats",()->refresh(0,14));}
    @Bean CronJob gygRefreshSeatsFarJob(){return job("gyg-refresh-seats-far",()->refresh(15,horizon));}
    @Bean CronJob gygPrepareHorizonJob(){return job("gyg-prepare-horizon",this::prepare);}
    private static CronJob job(String name,Runnable work){return new CronJob(){public String name(){return name;}public void run(){work.run();}};}
    private List<GygInventoryPool> eligiblePools(){
        var result=new ArrayList<GygInventoryPool>();
        for(var env:ChannelEnvironment.values()){
            UUID cursor=null;
            while(true){
                var page=pools.findAll(env,cursor,100);
                for(var pool:page){
                    var owners=products.findByExcursionId(env,pool.snapshot().excursionId(),1000);
                    if(owners.size()==1000)throw new IllegalStateException("Too many products bound to one source");
                    if(owners.stream().flatMap(p->p.snapshot().options().stream()).anyMatch(o->o.mapping().privatePackage()!=null
                        &&o.configuration()!=null&&o.configuration().inventory()!=null&&o.configuration().inventory().poolId().equals(pool.snapshot().id())))continue;
                    boolean eligible=owners.stream().anyMatch(p->p.snapshot().options().stream().anyMatch(o->o.mapping().privatePackage()==null
                        &&o.configuration()!=null&&o.configuration().inventory()!=null&&o.configuration().inventory().poolId().equals(pool.snapshot().id())
                        &&SalesReadiness.lifecycle(env,p.snapshot().state(),o.state())&&SalesReadiness.configured(o.mapping(),o.configuration()).ready()));
                    if(eligible)result.add(pool);
                }
                if(page.size()<100)break;cursor=page.getLast().snapshot().id();
            }
        }
        return result;
    }
    public void refresh(int first,int last){
        // UTC +/- one day covers local dates at every source timezone without guessing a pool's zone.
        var today=clock.instant().atZone(ZoneOffset.UTC).toLocalDate();
        for(var pool:eligiblePools())for(var from=today.plusDays(Math.max(0,first-1));!from.isAfter(today.plusDays(last+1));from=from.plusDays(120)){
            var to=from.plusDays(119).isAfter(today.plusDays(last+1))?today.plusDays(last+1):from.plusDays(119);
            var state=pool.snapshot();
            try {
                var outcomes=source.fetchRange(state.environment(),state.excursionId(),from,to);
                for(var entry:outcomes.entrySet())apply(state,entry.getKey(),entry.getValue());
            }catch(RuntimeException failure){log.error("Source seat refresh failed for {} {}",state.environment(),state.id(),failure);}
        }
    }
    private void apply(GygInventoryPool.State pool,LocalDate date,SourceSeatAvailabilityGateway.Outcome outcome){
        tx.executeWithoutResult(status->{
            pools.lock(pool.environment(),pool.id());var id=new InventoryDayId(pool.environment(),pool.id(),date);
            var day=days.findByIdForUpdate(id).orElseGet(()->GygInventoryDay.create(id));
            var before=day.snapshot().source();var incoming=outcome.snapshot();
            if(incoming==null){
                if(!Objects.equals(day.snapshot().sourceProblem(),outcome.unavailableReason())){day.sourceUnavailable(outcome.unavailableReason());days.save(day);changes.record(pool.environment(),pool.id(),date);}return;
            }
            if(before!=null && (incoming.revision()<before.revision()||incoming.observedAt().isBefore(before.observedAt())))return;
            if(before!=null && before.sameContent(incoming) && day.snapshot().sourceProblem()==null){
                // Refresh before expiry, but avoid writing every poll while enough freshness remains.
                Duration threshold=date.isAfter(clock.instant().atZone(incoming.zone()).toLocalDate().plusDays(14))?Duration.ofHours(8):Duration.ofMinutes(4);
                Duration validity=threshold.equals(Duration.ofHours(8))?Duration.ofHours(12):Duration.ofMinutes(30);
                if(before.validUntil().isAfter(clock.instant().plus(threshold)) && !before.validUntil().isAfter(before.observedAt().plus(validity)))return;
                if(day.refreshFreshness(incoming))days.save(day);return;
            }
            if(day.apply(incoming,pool.excursionId())){days.save(day);changes.record(pool.environment(),pool.id(),date);}
        });
    }
    public void prepare(){
        var run=new PrepareSharedAvailability.Run();int writtenDates=0;
        var today=clock.instant().atZone(ZoneOffset.UTC).toLocalDate();
        var eligible=eligiblePools();
        // Date first: near-term departures across all resources take priority over distant ones.
        for(var date=today;!date.isAfter(today.plusDays(horizon));date=date.plusDays(1))for(var pool:eligible){
            try {
                int written=preparation.prepare(pool.snapshot().environment(),pool.snapshot().id(),date,run);
                if(written>0 && ++writtenDates>=maxDates)return;
            }catch(NoSuchElementException missing){ /* Source refresh has not materialized this date yet. */ }
            catch(RuntimeException failure){log.warn("GYG price preparation failed for {} {}: {}",pool.snapshot().id(),date,failure.getMessage());if(++writtenDates>=maxDates)return;}
        }
    }
}
