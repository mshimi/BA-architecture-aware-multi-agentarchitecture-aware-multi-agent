package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.AvailabilityPushLedger;
import com.example.demo.getyourguide.internal.domain.inventory.GygInventoryPoolRepository;
import com.example.demo.getyourguide.internal.domain.product.GygProductRepository;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Coalesce inventory changes and calculate each bound option's desired slot payload atomically. */
@Service
public class AvailabilityPushPlanner {
    private final AvailabilityPushLedger ledger;
    private final GygProductRepository products;
    private final GygInventoryPoolRepository pools;
    private final QueryAvailabilityUseCase availability;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final int horizon;
    public AvailabilityPushPlanner(AvailabilityPushLedger ledger,GygProductRepository products,GygInventoryPoolRepository pools,
            QueryAvailabilityUseCase availability,PlatformTransactionManager manager,Clock clock,
            @Value("${app.getyourguide.push.horizon-days:365}") int horizon) {
        if(horizon<1||horizon>730)throw new IllegalArgumentException("Invalid GYG push horizon");
        this.ledger=ledger;this.products=products;this.pools=pools;this.availability=availability;this.clock=clock;
        this.horizon=horizon;this.tx=new TransactionTemplate(manager);
    }
    private record Resource(ChannelEnvironment env,UUID pool,LocalDate date) {}
    public void plan() {
        tx.executeWithoutResult(status->{
            if(!ledger.lockPlanner())return;
            var batch=ledger.claimChanges(200);
            var grouped=new LinkedHashSet<Resource>();
            batch.forEach(c->grouped.add(new Resource(c.environment(),c.poolId(),c.date())));
            for(var resource:grouped)plan(resource);
            ledger.acknowledgeChanges(batch,clock.instant());
            ledger.retainChangesSince(clock.instant().minus(Duration.ofDays(30)));
        });
    }
    private void plan(Resource resource){
        var pool=pools.find(resource.env(),resource.pool()).orElseThrow();
        var owners=products.findByExcursionId(resource.env(),pool.snapshot().excursionId(),1000);
        if(owners.size()==1000)throw new IllegalStateException("Too many products for availability delivery");
        var from=resource.date()==null?clock.instant().atOffset(ZoneOffset.UTC):resource.date().minusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        var until=resource.date()==null?from.plusDays(horizon):from.plusDays(3);
        for(var owner:owners)for(var option:owner.snapshot().options()){
            if(option.configuration()==null||option.configuration().inventory()==null||!option.configuration().inventory().poolId().equals(resource.pool()))continue;
            var query=new QueryAvailabilityUseCase.Query(resource.env(),option.supplierProductId(),from,until);
            var response=availability.execute(query).fold(x->x,f->{
                if(f.kind()==UseCaseContract.FailureKind.NOT_FOUND)return null;
                throw new IllegalStateException(f.message());
            });
            var desired=new LinkedHashMap<Instant,SlotVacancies>();
            if(response!=null)for(var occurrence:response.occurrences()){
                if(occurrence.retailPrices().isEmpty())continue;
                var date=OffsetDateTime.of(occurrence.departure().date(),occurrence.departure().startTime(),occurrence.departure().offset());
                var prices=occurrence.retailPrices().stream().sorted(Comparator.comparing(p->p.category().name()))
                    .map(p->new RetailPrice(p.category().name(),p.unitPrice().amount().movePointRight(p.unitPrice().currency().fractionDigits()).longValueExact())).toList();
                desired.put(date.toInstant(),new SlotVacancies(date,occurrence.vacancies().orElse(0),List.of(),occurrence.cutoff().orElse(Duration.ZERO).toSeconds(),occurrence.retailPrices().getFirst().unitPrice().currency().name(),prices));
            }
            
            var old=ledger.plannedSlots(resource.env(),option.supplierProductId().value(),from.toInstant(),until.toInstant());
            for(var slot:old)desired.putIfAbsent(slot.dateTime().toInstant(),slot.closed());
            for(var slot:desired.values())ledger.plan(resource.env(),option.supplierProductId().value(),slot,clock.instant());
        }
    }
}
