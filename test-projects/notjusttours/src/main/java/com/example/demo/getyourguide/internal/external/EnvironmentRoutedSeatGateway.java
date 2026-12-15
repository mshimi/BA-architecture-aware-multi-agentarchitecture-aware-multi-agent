package com.example.demo.getyourguide.internal.external;
import com.example.demo.getyourguide.internal.application.ports.SourceSeatAvailabilityGateway;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.LocalDate;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
@Component @Primary
public class EnvironmentRoutedSeatGateway implements SourceSeatAvailabilityGateway {
    private final LiveSourceSeatAvailabilityGateway live;private final FakeSourceSeatAvailabilityGateway fake;private final boolean sandboxLive;
    public EnvironmentRoutedSeatGateway(LiveSourceSeatAvailabilityGateway live,FakeSourceSeatAvailabilityGateway fake,@Value("${app.getyourguide.inventory.live-in-sandbox:false}")boolean sandboxLive){this.live=live;this.fake=fake;this.sandboxLive=sandboxLive;}
    private SourceSeatAvailabilityGateway route(ChannelEnvironment env){return env==ChannelEnvironment.PRODUCTION||sandboxLive&&env==ChannelEnvironment.SANDBOX?live:fake;}
    public Outcome fetch(Query q){return route(q.environment()).fetch(q);}
    public Map<LocalDate,Outcome> fetchRange(ChannelEnvironment env,UUID excursion,LocalDate from,LocalDate to){return route(env).fetchRange(env,excursion,from,to);}
}
