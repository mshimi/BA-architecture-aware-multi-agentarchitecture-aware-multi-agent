package com.example.demo.getyourguide.internal.domain.product.pricing;
import com.example.demo.getyourguide.internal.domain.shared.*;
import com.example.demo.getyourguide.internal.domain.product.SupplierProductId;
import com.example.demo.shared.domain.money.Money;
import java.time.*;
/** Saved group price. Availability independently checks lifecycle and the inventory's origin. */
public record PreparedPrivateDeparture(ChannelEnvironment environment,SupplierProductId supplierProductId,
    long optionRevision,long configurationVersion,Departure departure,Money highestCost,Money sellingPrice,
    Instant preparedAt,Instant validUntil) {
    public PreparedPrivateDeparture {
        if(environment==null || !validUntil.isAfter(preparedAt))
            throw new IllegalArgumentException("Environment and valid preparation period are required");
    }
    public OffsetDateTime start() { return OffsetDateTime.of(departure.date(),departure.startTime(),departure.offset()); }
}
