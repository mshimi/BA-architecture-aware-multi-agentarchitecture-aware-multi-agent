package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.application.ports.AvailabilityPushSink;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** The configured destination is used for every environment, including portal certification. */
@Component
@ConditionalOnProperty(name="app.getyourguide.push.sink", havingValue="http", matchIfMissing=true)
public class HttpAvailabilityPushSink implements AvailabilityPushSink {
    private final GygSupplierApiClient client;
    public HttpAvailabilityPushSink(GygSupplierApiClient client) { this.client=client; }
    public void deliver(ChannelEnvironment env, String option, List<GygSupplierApiClient.SlotVacancies> slots) {
        try { client.notifyAvailabilityUpdate(option, slots); }
        catch(GygSupplierApiClient.GygClientException failure) {
            throw new DeliveryFailure(failure.invalidProduct()?"INVALID_PRODUCT":failure.rateLimited()?"429":Integer.toString(failure.status()), failure);
        }
    }
}
