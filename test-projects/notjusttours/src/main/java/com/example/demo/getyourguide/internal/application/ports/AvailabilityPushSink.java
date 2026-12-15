package com.example.demo.getyourguide.internal.application.ports;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.getyourguide.internal.external.GygSupplierApiClient.SlotVacancies;
import java.util.List;

/** Outbound delivery boundary. Returning normally means the entire batch was accepted. */
public interface AvailabilityPushSink {
    void deliver(ChannelEnvironment environment, String supplierProductId, List<SlotVacancies> slots);
    final class DeliveryFailure extends RuntimeException {
        private final String code;
        public DeliveryFailure(String code, Throwable cause) { super(code, cause); this.code=code; }
        public String code() { return code; }
        public boolean invalidProduct() { return "INVALID_PRODUCT".equals(code); }
        public boolean rateLimited() { return "429".equals(code); }
    }
}
