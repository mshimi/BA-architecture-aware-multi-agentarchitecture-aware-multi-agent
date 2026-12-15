package com.example.demo.getyourguide.internal.application.ports;
import com.example.demo.getyourguide.internal.domain.inventory.SourceSeatSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.LocalDate;
import java.util.*;

/** Source boundary owned only by GYG. Future adapters translate transport messages, never foreign Java types. */
public interface SourceSeatAvailabilityGateway {
    Outcome fetch(Query query);
    default Map<LocalDate,Outcome> fetchRange(ChannelEnvironment environment,UUID excursionId,LocalDate from,LocalDate to){
        if(from==null||to==null||to.isBefore(from)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>=120)throw new IllegalArgumentException("Seat range must contain 1–120 days");
        Map<LocalDate,Outcome> result=new LinkedHashMap<>();
        for(var date=from;!date.isAfter(to);date=date.plusDays(1))result.put(date,fetch(new Query(environment,excursionId,date)));
        return result;
    }
    record Query(ChannelEnvironment environment, UUID excursionId, LocalDate date) {}
    record Outcome(SourceSeatSnapshot snapshot, String unavailableReason) {
        public static Outcome missing(String reason) { return new Outcome(null, reason); }
    }
}
