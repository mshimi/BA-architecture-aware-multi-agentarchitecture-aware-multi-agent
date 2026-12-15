package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.application.ports.SourceSeatAvailabilityGateway;
import com.example.demo.getyourguide.internal.domain.inventory.SourceSeatSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.core.io.Resource;
import tools.jackson.databind.json.JsonMapper;

/** Explicit file fixtures. Unknown sources/dates never become available; no real catalog reads occur. */
@Component
public class FakeSourceSeatAvailabilityGateway implements SourceSeatAvailabilityGateway {
    private final Resource resource;
    public FakeSourceSeatAvailabilityGateway(@Value("${app.getyourguide.inventory.fixture:classpath:gyg-seat-fixtures.json}") Resource resource) {
        this.resource=resource;
    }
    private Map<Query,SourceSeatSnapshot> fixtures() {
        try (var input=resource.getInputStream()) {
            Map<Query,SourceSeatSnapshot> fixtures=new HashMap<>();
            for(var snapshot:JsonMapper.builder().build().readValue(input, SourceSeatSnapshot[].class)) {
                var key=new Query(snapshot.environment(),snapshot.excursionId(),snapshot.date());
                if (snapshot.environment()==ChannelEnvironment.PRODUCTION || snapshot.origin()!=SourceSeatSnapshot.Origin.FAKE || fixtures.putIfAbsent(key,snapshot)!=null)
                    throw new IllegalArgumentException("Invalid or duplicate fake seat fixture");
            }
            return fixtures;
        } catch (java.io.IOException e) { throw new IllegalStateException("Cannot read explicit GYG seat fixtures",e); }
    }
    /**
     * Development fixture only. Replace with a source integration returning versioned physical capacity
     * and non-GYG commitments for each authoritative resource bucket. A future GYG-owned listener passes
     * translated snapshots to ApplySourceSeatSnapshotUseCase. Preserve local claims; exclude GYG from
     * source totals to avoid double subtraction. Live bookings also need atomic source seat claims;
     * snapshots alone never reserve physical seats. This adapter does not register a listener.
     */
    public Outcome fetch(Query query) {
        if(query.environment()==ChannelEnvironment.PRODUCTION) return Outcome.missing("Live seat integration is not connected");
        SourceSeatSnapshot snapshot;
        try { snapshot=fixtures().get(query); }
        catch(RuntimeException invalid) { return Outcome.missing("Simulated source fixtures are unavailable or invalid"); }
        return snapshot==null ? Outcome.missing("No simulated seat fixture for this excursion and date") : new Outcome(snapshot,null);
    }
}
