package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.application.ports.SourceSeatAvailabilityGateway;
import com.example.demo.getyourguide.internal.domain.inventory.SourceSeatSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;
/** HTTP DTOs are owned here; no catalog Java type crosses the module boundary. */
@Component
public class LiveSourceSeatAvailabilityGateway implements SourceSeatAvailabilityGateway {
    private final CatalogSourceHttpClient source;private final Clock clock;
    public LiveSourceSeatAvailabilityGateway(CatalogSourceHttpClient source,Clock clock){this.source=source;this.clock=clock;}
    public Outcome fetch(Query q){return fetchRange(q.environment(),q.excursionId(),q.date(),q.date()).get(q.date());}
    public Map<LocalDate,Outcome> fetchRange(ChannelEnvironment env,UUID excursion,LocalDate from,LocalDate to){
        if(from==null||to==null||to.isBefore(from)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>=120)throw new IllegalArgumentException("Seat range must contain 1–120 days");
        Map<LocalDate,Outcome> result=new LinkedHashMap<>();
        for(var date=from;!date.isAfter(to);date=date.plusDays(1))result.put(date,Outcome.missing("Source has no departure on this date"));
        try {
            var facts=source.get(excursion,"/seats?from="+from+"&to="+to,SeatFacts.class).orElseThrow();
            if(facts.schemaVersion()!=1 || !excursion.equals(facts.excursionId()))throw new IllegalArgumentException("Unsupported seat contract");
            for(var day:facts.days())if(result.containsKey(day.date()))result.put(day.date(),map(env,facts,day,clock.instant()));
        }catch(RuntimeException failure){result.replaceAll((date,old)->Outcome.missing("Live source seat information is unavailable"));}
        return result;
    }
    static Outcome map(ChannelEnvironment env,SeatFacts facts,Day day,Instant now){
        if(day.slots().isEmpty())return Outcome.missing("Source has no departure on this date");
        boolean pooled=day.slots().stream().allMatch(s->s.perDepartureCapacity()==0&&s.pooledCapacity()>0)
                &&day.slots().stream().map(Slot::pooledCapacity).distinct().count()==1;
        boolean separate=day.slots().stream().allMatch(s->s.pooledCapacity()==0);
        if(!pooled&&!separate)return Outcome.missing("Mixed or unequal pooled source capacity is unsupported");
        // A stop-sale must not close a sibling start that shares a pool. Omit stopped starts for DAY_POOL.
        var advertised=pooled?day.slots().stream().filter(s->!s.stopSale()).toList():day.slots();
        if(advertised.isEmpty())advertised=day.slots();
        var buckets=new LinkedHashMap<String,SourceSeatSnapshot.Seats>();
        boolean anyOpen=day.slots().stream().anyMatch(s->!s.stopSale());
        if(pooled)buckets.put("DAY",new SourceSeatSnapshot.Seats(anyOpen?day.slots().getFirst().pooledCapacity():0,day.heldOnDay()));
        else for(var slot:day.slots())buckets.put(slot.startTime().toString(),new SourceSeatSnapshot.Seats(slot.stopSale()?0:slot.perDepartureCapacity(),slot.heldOnSlot()));
        var zone=ZoneId.of(facts.zoneId());
        Duration validity=day.date().isAfter(now.atZone(zone).toLocalDate().plusDays(14))?Duration.ofHours(12):Duration.ofMinutes(30);
        return new Outcome(new SourceSeatSnapshot(env,facts.excursionId(),day.date(),zone,pooled?SourceSeatSnapshot.Scope.DAY_POOL:SourceSeatSnapshot.Scope.PER_DEPARTURE,
                facts.observedAt().toEpochMilli(),facts.observedAt(),facts.observedAt().plus(validity),SourceSeatSnapshot.Origin.LIVE,facts.sellable()&&anyOpen,
                advertised.stream().map(Slot::startTime).toList(),buckets),null);
    }
    record SeatFacts(int schemaVersion,UUID excursionId,String zoneId,boolean sellable,Instant observedAt,List<Day> days){}
    record Day(LocalDate date,List<Slot> slots,int heldOnDay){}
    record Slot(LocalTime startTime,int perDepartureCapacity,int pooledCapacity,int heldOnSlot,boolean stopSale){}
}
