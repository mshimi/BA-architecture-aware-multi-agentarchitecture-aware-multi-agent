package com.example.demo.getyourguide.internal.infrastructure.persistence;

import com.example.demo.getyourguide.internal.application.ports.AvailabilityPushSink;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.SlotVacancies;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Local evidence only; never acknowledge a production delivery without contacting GetYourGuide. */
@Component
@ConditionalOnProperty(name="app.getyourguide.push.sink", havingValue="recording")
public class RecordingAvailabilityPushSink implements AvailabilityPushSink {
    private final JdbcAggregateStore store;
    private final GygSnapshotCodec codec=new GygSnapshotCodec();
    public RecordingAvailabilityPushSink(JdbcAggregateStore store) { this.store=store; }
    public void deliver(ChannelEnvironment env, String option, List<SlotVacancies> slots) {
        if(env==ChannelEnvironment.PRODUCTION)throw new IllegalStateException("Recording sink cannot acknowledge Production delivery");
        store.jdbc.update("insert into gyg_sandbox_pushes(environment,product_id,payload) values(:env,:option,cast(:payload as jsonb))",
            Map.of("env",env.name(),"option",option,"payload",codec.write(slots)));
    }
}
