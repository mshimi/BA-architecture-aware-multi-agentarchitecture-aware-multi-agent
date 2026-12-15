package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.application.ports.PrivateResourceAvailabilityGateway;
import com.example.demo.getyourguide.internal.domain.inventory.*;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;
/** Explicitly admin-requested Sandbox simulation. Counts are never inferred from catalog seat counts. */
@Component
public class FakePrivateResourceAvailabilityGateway implements PrivateResourceAvailabilityGateway {
    public SourceSeatSnapshot simulate(ChannelEnvironment env,UUID source,LocalDate date,ZoneId zone,List<LocalTime> starts,
        int resources,int passengers,long revision,Instant now) {
        if(env!=ChannelEnvironment.SANDBOX || resources<0 || resources>100)
            throw new IllegalArgumentException("Simulate 0–100 private resources in Sandbox only");
        Map<String,SourceSeatSnapshot.Seats> buckets=new HashMap<>();
        for(var start:starts) buckets.put(start.toString(),new SourceSeatSnapshot.Seats(resources,0));
        return new SourceSeatSnapshot(env,source,date,zone,SourceSeatSnapshot.Scope.PER_DEPARTURE,revision,now,now.plus(Duration.ofHours(24)),
            SourceSeatSnapshot.Origin.FAKE,true,starts,buckets,CapacityUnit.GROUP,passengers);
    }
}
