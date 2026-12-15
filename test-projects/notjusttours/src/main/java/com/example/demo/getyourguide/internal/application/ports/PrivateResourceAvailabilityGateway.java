package com.example.demo.getyourguide.internal.application.ports;
import com.example.demo.getyourguide.internal.domain.inventory.SourceSeatSnapshot;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.*;
import java.util.*;
/** Internal source boundary. A future adapter must fetch resource identity, passenger capacity and non-GYG
 * commitments and coordinate exclusive claims atomically across channels. An event snapshot alone cannot
 * reserve a boat. No listener or foreign business-module Java import is implemented here. */
public interface PrivateResourceAvailabilityGateway {
    SourceSeatSnapshot simulate(ChannelEnvironment environment,UUID excursionId,LocalDate date,ZoneId zone,
        List<LocalTime> starts,int resources,int passengersPerResource,long revision,Instant now);
}
