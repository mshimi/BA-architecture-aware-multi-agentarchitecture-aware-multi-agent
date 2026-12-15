package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.*;
import com.example.demo.getyourguide.internal.config.GygProperties;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Deliver bounded batches; only acceptance advances sent state. Failures retain retry evidence. */
@Service
public class AvailabilityPushSender {
    private final AvailabilityPushLedger ledger;
    private final AvailabilityPushSink sink;
    private final GygProperties properties;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int slotsPerCall;
    public AvailabilityPushSender(AvailabilityPushLedger ledger,AvailabilityPushSink sink,GygProperties properties,
            PlatformTransactionManager manager,Clock clock,@Value("${app.getyourguide.push.max-slots-per-call:500}") int slotsPerCall) {
        if(slotsPerCall<1||slotsPerCall>500)throw new IllegalArgumentException("Invalid GYG push slot bound");
        this.ledger=ledger;this.sink=sink;this.properties=properties;this.tx=new TransactionTemplate(manager);this.clock=clock;this.slotsPerCall=slotsPerCall;
    }
    public void send() {
        if(!properties.push().enabled())return;
        // Leave time for the last bounded HTTP timeout before the Scheduler's 180-second deadline.
        final long deadline=System.nanoTime()+Duration.ofSeconds(120).toNanos();
        tx.executeWithoutResult(status->{
            if(!ledger.lockSender())return;
            int used=ledger.requestsSince(clock.instant().minus(Duration.ofMinutes(10)));
            int budget=Math.min(Math.max(1,properties.push().maxPerTenMinutes()/10),Math.max(0,properties.push().maxPerTenMinutes()-used));
            for(int request=0;request<budget&&System.nanoTime()<deadline;request++) {
                var now=clock.instant();
                var batch=ledger.due(now,slotsPerCall);
                if(batch.isEmpty())break;
                ledger.attempted(now);
                String error=null;boolean invalid=false,limited=false;
                try {
                    sink.deliver(batch.getFirst().environment(),batch.getFirst().option(),batch.stream().map(AvailabilityPushLedger.Pending::desired).toList());
                } catch(AvailabilityPushSink.DeliveryFailure failure) {
                    invalid=failure.invalidProduct();limited=failure.rateLimited();error=failure.code();
                } catch(RuntimeException failure) { error="DELIVERY_FAILED"; }
                for(var item:batch) {
                    if(error==null)ledger.accepted(item,now);
                    else {
                        long seconds=limited?60:Math.min(3600,60L<<Math.min(item.attempts(),6));
                        ledger.failed(item,error,!invalid,now.plusSeconds(seconds),now);
                    }
                }
                if(invalid)ledger.abandonOption(batch.getFirst().environment(),batch.getFirst().option());
                if(limited)break;
            }
        });
    }
}
