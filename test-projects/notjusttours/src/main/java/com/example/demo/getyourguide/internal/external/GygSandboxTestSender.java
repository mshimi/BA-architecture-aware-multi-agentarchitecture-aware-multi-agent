package com.example.demo.getyourguide.internal.external;

import com.example.demo.getyourguide.internal.config.GygProperties;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.SlotVacancies;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Explicit admin certification sends; never uses the configured production destination or push ledger. */
@Component
public class GygSandboxTestSender {
    public static final String BASE_URL = "https://supplier-api.getyourguide.com/sandbox";
    public static final String ENDPOINT = BASE_URL + "/1/notify-availability-update";
    private final HttpGygSupplierApiClient client;

    @Autowired
    public GygSandboxTestSender(GygProperties properties) {
        this(properties, HttpGygSupplierApiClient.builder());
    }

    GygSandboxTestSender(GygProperties properties, RestClient.Builder builder) {
        var outbound = new GygProperties.Outbound(BASE_URL, properties.outbound().username(), properties.outbound().password());
        client = new HttpGygSupplierApiClient(HttpGygSupplierApiClient.client(outbound, builder), outbound.configured());
    }

    public static Map<String, ?> payload(String productId, List<SlotVacancies> slots) {
        return HttpGygSupplierApiClient.notification(productId, slots);
    }

    public void send(String productId, List<SlotVacancies> slots) {
        client.notifyAvailabilityUpdate(productId, slots);
    }
}
